package ni.edu.uam.GimnasioAPI.ia;

import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.exceptions.ServicioIaNoDisponibleException;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cualquier proveedor con la API de chat "compatible con OpenAI" (POST /chat/completions e
 * imagen como image_url con data URL): Groq, OpenRouter, Gemini, Together y otros. Cambiar
 * de proveedor es cambiar IA_API_URL, IA_API_KEY e IA_MODELO.
 */
@Slf4j
public class AnalizadorVisionOpenAi implements AnalizadorVision {

    private static final int MAXIMO_DETALLE_ERROR = 300;

    private final RestClient restClient;
    private final ObjectMapper json;
    private final String apiKey;
    private final String modelo;

    public AnalizadorVisionOpenAi(String apiUrl, String apiKey, String modelo, ObjectMapper json) {
        // Tiempos propios: una foto tarda en analizarse, pero un proveedor colgado no puede
        // dejar el hilo de la petición esperando para siempre.
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(Duration.ofSeconds(60));
        String base = apiUrl == null ? "" : apiUrl.trim().replaceAll("/+$", "");
        this.restClient = RestClient.builder().baseUrl(base).requestFactory(fabrica).build();
        this.json = json;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.modelo = modelo == null ? "" : modelo.trim();
    }

    @Override
    public String nombre() {
        return "IA compatible con OpenAI (" + modelo + ")";
    }

    @Override
    public boolean estaConfigurado() {
        return !apiKey.isBlank() && !modelo.isBlank();
    }

    @Override
    public JsonNode analizar(String instrucciones, String pedido, ImagenAnalisis imagen) {
        if (!estaConfigurado()) {
            throw new ServicioIaNoDisponibleException("El análisis con IA no está configurado en este gimnasio.");
        }
        String respuesta;
        try {
            respuesta = restClient.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(construirPayload(instrucciones, pedido, imagen))
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            String detalle = e.getResponseBodyAsString();
            if (detalle.length() > MAXIMO_DETALLE_ERROR) {
                detalle = detalle.substring(0, MAXIMO_DETALLE_ERROR) + "...";
            }
            log.warn("{} respondió {}: {}", nombre(), e.getStatusCode().value(), detalle);
            throw new ServicioIaNoDisponibleException(e.getStatusCode().value() == 429
                    ? "El servicio de IA está ocupado en este momento. Intenta de nuevo en unos minutos."
                    : "No se pudo analizar ahora. Intenta de nuevo más tarde.");
        } catch (ResourceAccessException e) {
            log.warn("{} no respondió: {}", nombre(), e.getMessage());
            throw new ServicioIaNoDisponibleException("El servicio de IA no respondió. Intenta de nuevo en un momento.");
        }
        return leerContenido(respuesta);
    }

    Map<String, Object> construirPayload(String instrucciones, String pedido, ImagenAnalisis imagen) {
        List<Map<String, Object>> contenido = new ArrayList<>();
        contenido.add(Map.of("type", "text", "text", pedido));
        if (imagen != null) {
            contenido.add(Map.of("type", "image_url", "image_url", Map.of("url", imagen.comoDataUrl())));
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("model", modelo);
        payload.put("messages", List.of(
                Map.of("role", "system", "content", instrucciones),
                Map.of("role", "user", "content", contenido)
        ));
        // Modo JSON: lo aceptan los proveedores compatibles, también con imágenes.
        payload.put("response_format", Map.of("type", "json_object"));
        payload.put("max_tokens", 1500);
        return payload;
    }

    /** choices[0].message.content trae el JSON como texto; algunos modelos lo envuelven en ```json. */
    JsonNode leerContenido(String respuesta) {
        try {
            JsonNode raiz = json.readTree(respuesta == null ? "" : respuesta);
            String texto = raiz.path("choices").path(0).path("message").path("content").asString("");
            String limpio = texto.trim();
            if (limpio.startsWith("```")) {
                limpio = limpio.replaceFirst("^```(json)?", "").replaceFirst("```\\s*$", "").trim();
            }
            JsonNode contenido = json.readTree(limpio);
            if (contenido == null || !contenido.isObject()) {
                throw new ServicioIaNoDisponibleException("La IA devolvió una respuesta inesperada. Intenta de nuevo.");
            }
            return contenido;
        } catch (JacksonException e) {
            log.warn("{} devolvió algo que no es JSON: {}", nombre(), e.getOriginalMessage());
            throw new ServicioIaNoDisponibleException("La IA devolvió una respuesta inesperada. Intenta de nuevo.");
        }
    }
}
