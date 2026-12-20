package ni.edu.uam.GimnasioAPI.ia;

import com.sun.net.httpserver.HttpServer;
import ni.edu.uam.GimnasioAPI.exceptions.ServicioIaNoDisponibleException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * El cliente compatible con OpenAI contra un servidor local que hace de proveedor: se revisa
 * exactamente lo que se envía y cómo se lee la respuesta, sin gastar cuota real.
 */
class AnalizadorVisionOpenAiTest {

    /** JPEG mínimo: basta con la firma FF D8 FF para la validación. */
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10};

    private final ObjectMapper json = new ObjectMapper();
    private HttpServer servidor;
    private volatile int estado = 200;
    private volatile String respuesta = "";
    private volatile String ruta;
    private volatile String autorizacion;
    private volatile String recibido;

    @BeforeEach
    void levantarProveedorFalso() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            ruta = intercambio.getRequestURI().getPath();
            autorizacion = intercambio.getRequestHeaders().getFirst("Authorization");
            recibido = new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] cuerpo = respuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estado, cuerpo.length);
            try (OutputStream salida = intercambio.getResponseBody()) {
                salida.write(cuerpo);
            }
        });
        servidor.start();
    }

    @AfterEach
    void apagar() {
        servidor.stop(0);
    }

    private AnalizadorVisionOpenAi cliente(String clave) {
        return new AnalizadorVisionOpenAi("http://127.0.0.1:" + servidor.getAddress().getPort() + "/v1/", clave, "modelo-vision", json);
    }

    private String conContenido(String contenido) {
        return json.writeValueAsString(java.util.Map.of("choices", java.util.List.of(
                java.util.Map.of("message", java.util.Map.of("role", "assistant", "content", contenido)))));
    }

    @Test
    void enviaElFormatoCompatibleConOpenAiConLaFotoComoDataUrl() {
        respuesta = conContenido("{\"resumen\":\"ok\"}");

        JsonNode resultado = cliente("clave-prueba").analizar("reglas", "datos", new ImagenAnalisis("image/jpeg", JPEG));

        assertThat(resultado.path("resumen").asString()).isEqualTo("ok");
        assertThat(ruta).isEqualTo("/v1/chat/completions");
        assertThat(autorizacion).isEqualTo("Bearer clave-prueba");
        JsonNode enviado = json.readTree(recibido);
        assertThat(enviado.path("model").asString()).isEqualTo("modelo-vision");
        assertThat(enviado.path("response_format").path("type").asString()).isEqualTo("json_object");
        assertThat(enviado.path("messages").path(0).path("role").asString()).isEqualTo("system");
        assertThat(enviado.path("messages").path(0).path("content").asString()).isEqualTo("reglas");
        JsonNode contenido = enviado.path("messages").path(1).path("content");
        assertThat(contenido.path(0).path("text").asString()).isEqualTo("datos");
        assertThat(contenido.path(1).path("image_url").path("url").asString()).startsWith("data:image/jpeg;base64,");
    }

    @Test
    void sinFotoSoloMandaTexto() {
        respuesta = conContenido("{\"a\":1}");

        cliente("clave").analizar("reglas", "datos", null);

        assertThat(json.readTree(recibido).path("messages").path(1).path("content").size()).isEqualTo(1);
    }

    @Test
    void leeElJsonAunqueVengaEnvueltoEnUnBloqueDeCodigo() {
        respuesta = conContenido("```json\n{\"calorias\": 520}\n```");

        assertThat(cliente("clave").analizar("r", "d", null).path("calorias").asInt()).isEqualTo(520);
    }

    @Test
    void unLimiteDelProveedorSeTraduceEnUnMensajeClaro() {
        estado = 429;
        respuesta = "{\"error\":{\"message\":\"Rate limit reached\"}}";

        assertThatThrownBy(() -> cliente("clave").analizar("r", "d", null))
                .isInstanceOf(ServicioIaNoDisponibleException.class)
                .hasMessageContaining("ocupado");
    }

    @Test
    void unaRespuestaQueNoEsJsonNoRompeLaApi() {
        respuesta = conContenido("Lo siento, no puedo ayudar con eso.");

        assertThatThrownBy(() -> cliente("clave").analizar("r", "d", null))
                .isInstanceOf(ServicioIaNoDisponibleException.class)
                .hasMessageContaining("inesperada");
    }

    @Test
    void sinClaveNoLlamaAlProveedor() {
        AnalizadorVisionOpenAi sinClave = cliente("");

        assertThat(sinClave.estaConfigurado()).isFalse();
        assertThatThrownBy(() -> sinClave.analizar("r", "d", null)).isInstanceOf(ServicioIaNoDisponibleException.class);
        assertThat(recibido).isNull();
    }
}
