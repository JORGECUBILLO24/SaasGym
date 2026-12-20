package ni.edu.uam.GimnasioAPI.nutricion;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** El cliente de USDA contra un servidor local con la forma real de /foods/search. */
class BaseNutricionalUsdaTest {

    static final String AGUACATE = """
            {"foods":[
              {"fdcId":1,"description":"Sin energía","foodNutrients":[{"nutrientNumber":"203","value":1.0}]},
              {"fdcId":171706,"description":"Avocados, raw, California","foodNutrients":[
                {"nutrientNumber":"208","unitName":"KCAL","value":167.0},
                {"nutrientNumber":"203","unitName":"G","value":1.96},
                {"nutrientNumber":"205","unitName":"G","value":8.64},
                {"nutrientNumber":"204","unitName":"G","value":15.4}]}
            ]}""";

    private HttpServer servidor;
    private final AtomicInteger llamadas = new AtomicInteger();
    private volatile String consulta;
    private volatile String cuerpo = AGUACATE;
    private BaseNutricionalUsda base;

    @BeforeEach
    void levantar() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", x -> {
            llamadas.incrementAndGet();
            consulta = x.getRequestURI().getQuery();
            byte[] bytes = cuerpo.getBytes(StandardCharsets.UTF_8);
            x.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = x.getResponseBody()) {
                os.write(bytes);
            }
        });
        servidor.start();
        base = new BaseNutricionalUsda("http://127.0.0.1:" + servidor.getAddress().getPort(), "", new ObjectMapper());
    }

    @AfterEach
    void bajar() {
        servidor.stop(0);
    }

    @Test
    void tomaElPrimerAlimentoConEnergiaYGuardaEnCache() {
        var r = base.buscar("Avocado RAW");
        assertThat(r).isPresent();
        assertThat(r.get().kcal()).isEqualTo(167.0);
        assertThat(r.get().grasasG()).isEqualTo(15.4);
        assertThat(r.get().referencia()).contains("Avocados, raw").contains("171706");
        assertThat(consulta).contains("query=avocado raw").contains("api_key=DEMO_KEY").contains("Foundation");
        base.buscar("avocado raw");
        assertThat(llamadas.get()).isEqualTo(1);
    }

    @Test
    void usaLaEnergiaAtwaterSiNoHayLaClasica() {
        cuerpo = """
                {"foods":[{"fdcId":2,"description":"Egg","foodNutrients":[
                  {"nutrientNumber":"958","value":148.0},{"nutrientNumber":"203","value":12.4}]}]}""";
        assertThat(base.buscar("egg whole raw")).get().extracting(BaseNutricional.Nutrientes100g::kcal).isEqualTo(148.0);
    }

    @Test
    void sinResultadosOConServidorCaidoDevuelveVacio() {
        cuerpo = "{\"foods\":[]}";
        assertThat(base.buscar("xyz")).isEmpty();
        servidor.stop(0);
        assertThat(base.buscar("otro alimento")).isEmpty();
        assertThat(base.buscar("  ")).isEmpty();
    }
}
