package ni.edu.uam.GimnasioAPI.email;

import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;

/**
 * Base de los proveedores con API HTTP (HTTPS 443, que Render free sí deja salir).
 * Cada proveedor define cómo se autentica y cómo arma el JSON.
 */
abstract class EnviadorCorreoHttp implements EnviadorCorreo {

    private static final int MAXIMO_DETALLE_ERROR = 300;

    private final RestClient restClient;
    protected final String apiKey;
    protected final String remitente;

    protected EnviadorCorreoHttp(String apiUrl, String apiKey, String remitente) {
        // Se construye acá y no se inyecta RestClient.Builder: con tiempos de espera propios, un
        // proveedor lento no deja colgado el hilo @Async que envía.
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder().baseUrl(apiUrl).requestFactory(fabrica).build();
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.remitente = remitente == null ? "" : remitente.trim();
    }

    @Override
    public boolean estaConfigurado() {
        return !apiKey.isBlank() && !remitente.isBlank();
    }

    @Override
    public String remitente() {
        return remitente;
    }

    /** Encabezado de autenticación del proveedor: nombre y valor. */
    protected abstract Map.Entry<String, String> autenticacion();

    abstract Map<String, Object> construirPayload(CorreoSaliente correo);

    @Override
    public void enviar(CorreoSaliente correo) {
        Map.Entry<String, String> auth = autenticacion();
        try {
            restClient.post()
                    .header(auth.getKey(), auth.getValue())
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(construirPayload(correo))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientResponseException e) {
            // El motivo real viene en el cuerpo de la respuesta (clave inválida, remitente sin
            // verificar, cuenta pausada...). Sin él, el log no sirve para diagnosticar.
            String detalle = e.getResponseBodyAsString();
            if (detalle.length() > MAXIMO_DETALLE_ERROR) {
                detalle = detalle.substring(0, MAXIMO_DETALLE_ERROR) + "...";
            }
            throw new IllegalStateException(nombre() + " respondió " + e.getStatusCode().value() + ": " + detalle, e);
        }
    }

    /** Nombre visible seguro para un encabezado From: sin comillas, ángulos ni saltos de línea. */
    static String nombreVisible(String nombre) {
        String limpio = nombre == null ? "" : nombre.replaceAll("[\"<>\\r\\n]", " ").replaceAll("\\s+", " ").trim();
        return limpio.isBlank() ? "Gimnasio" : limpio;
    }
}
