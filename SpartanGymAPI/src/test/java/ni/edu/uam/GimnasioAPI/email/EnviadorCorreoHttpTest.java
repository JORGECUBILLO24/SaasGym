package ni.edu.uam.GimnasioAPI.email;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Brevo y Resend por su API HTTP, contra un servidor local que hace de proveedor: se revisa
 * exactamente lo que se enviaría (encabezados y JSON) sin mandar ningún correo real.
 */
class EnviadorCorreoHttpTest {

    private static final String CLAVE = "clave-de-prueba";
    private static final String REMITENTE = "avisos@gimnasio.test";
    private static final byte[] LOGO = {1, 2, 3, 4};

    private final ObjectMapper json = new ObjectMapper();
    private HttpServer servidor;
    private volatile int estadoRespuesta = 201;
    private volatile String cuerpoRespuesta = "{\"id\":\"abc\"}";
    private volatile String metodo;
    private volatile String ruta;
    private volatile String autorizacion;
    private volatile String apiKey;
    private volatile String recibido;

    @BeforeEach
    void levantarProveedorFalso() throws Exception {
        servidor = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        servidor.createContext("/", intercambio -> {
            metodo = intercambio.getRequestMethod();
            ruta = intercambio.getRequestURI().getPath();
            autorizacion = intercambio.getRequestHeaders().getFirst("Authorization");
            apiKey = intercambio.getRequestHeaders().getFirst("api-key");
            recibido = new String(intercambio.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            byte[] respuesta = cuerpoRespuesta.getBytes(StandardCharsets.UTF_8);
            intercambio.getResponseHeaders().add("Content-Type", "application/json");
            intercambio.sendResponseHeaders(estadoRespuesta, respuesta.length);
            try (OutputStream salida = intercambio.getResponseBody()) {
                salida.write(respuesta);
            }
        });
        servidor.start();
    }

    @AfterEach
    void apagar() {
        servidor.stop(0);
    }

    private String url(String ruta) {
        return "http://127.0.0.1:" + servidor.getAddress().getPort() + ruta;
    }

    private CorreoSaliente correo(boolean conLogo) {
        return new CorreoSaliente("Iron \"Gym\" <Norte>", List.of("socio@ejemplo.com"), List.of("a@ejemplo.com", "b@ejemplo.com"),
                "Asunto de prueba", "texto plano", "<p>html</p>",
                conLogo ? new CorreoSaliente.LogoInline("gimnasio-logo", "image/png", LOGO) : null);
    }

    @Test
    void resend_mandaBearerRemitenteConNombreCopiaOcultaYLogoIncrustado() throws Exception {
        EnviadorCorreoResend resend = new EnviadorCorreoResend(url("/emails"), CLAVE, REMITENTE);

        resend.enviar(correo(true));

        assertThat(metodo).isEqualTo("POST");
        assertThat(ruta).isEqualTo("/emails");
        assertThat(autorizacion).isEqualTo("Bearer " + CLAVE);
        JsonNode cuerpo = json.readTree(recibido);
        // Comillas y ángulos del nombre del gimnasio no pueden romper el encabezado From.
        assertThat(cuerpo.get("from").asString()).isEqualTo("\"Iron Gym Norte\" <" + REMITENTE + ">");
        assertThat(cuerpo.get("to").get(0).asString()).isEqualTo("socio@ejemplo.com");
        assertThat(cuerpo.get("bcc")).hasSize(2);
        assertThat(cuerpo.get("subject").asString()).isEqualTo("Asunto de prueba");
        assertThat(cuerpo.get("html").asString()).isEqualTo("<p>html</p>");
        assertThat(cuerpo.get("text").asString()).isEqualTo("texto plano");
        JsonNode adjunto = cuerpo.get("attachments").get(0);
        assertThat(adjunto.get("content_id").asString()).isEqualTo("gimnasio-logo");
        assertThat(adjunto.get("filename").asString()).isEqualTo("logo.png");
        assertThat(Base64.getDecoder().decode(adjunto.get("content").asString())).isEqualTo(LOGO);
        assertThat(resend.soportaLogoInline()).isTrue();
    }

    @Test
    void brevo_mandaApiKeySenderYDestinatariosComoObjetos() throws Exception {
        EnviadorCorreoBrevo brevo = new EnviadorCorreoBrevo(url("/v3/smtp/email"), CLAVE, REMITENTE);

        brevo.enviar(correo(false));

        assertThat(ruta).isEqualTo("/v3/smtp/email");
        assertThat(apiKey).isEqualTo(CLAVE);
        assertThat(autorizacion).isNull();
        JsonNode cuerpo = json.readTree(recibido);
        assertThat(cuerpo.get("sender").get("email").asString()).isEqualTo(REMITENTE);
        assertThat(cuerpo.get("sender").get("name").asString()).isEqualTo("Iron Gym Norte");
        assertThat(cuerpo.get("to").get(0).get("email").asString()).isEqualTo("socio@ejemplo.com");
        assertThat(cuerpo.get("bcc").get(1).get("email").asString()).isEqualTo("b@ejemplo.com");
        assertThat(cuerpo.get("htmlContent").asString()).isEqualTo("<p>html</p>");
        assertThat(cuerpo.get("textContent").asString()).isEqualTo("texto plano");
        // Brevo no incrusta por CID: el servicio no le pasa el logo subido.
        assertThat(brevo.soportaLogoInline()).isFalse();
    }

    @Test
    void siElProveedorRechazaElEnvio_elErrorTraeSuMotivo() {
        estadoRespuesta = 403;
        cuerpoRespuesta = "{\"message\":\"The gimnasio.test domain is not verified\"}";
        EnviadorCorreoResend resend = new EnviadorCorreoResend(url("/emails"), CLAVE, REMITENTE);

        assertThatThrownBy(() -> resend.enviar(correo(false)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("403")
                .hasMessageContaining("domain is not verified");
    }

    @Test
    void sinClaveOSinRemitente_noEstaConfigurado() {
        assertThat(new EnviadorCorreoResend(url("/"), "", REMITENTE).estaConfigurado()).isFalse();
        assertThat(new EnviadorCorreoBrevo(url("/"), CLAVE, " ").estaConfigurado()).isFalse();
        assertThat(new EnviadorCorreoBrevo(url("/"), CLAVE, REMITENTE).estaConfigurado()).isTrue();
    }
}
