package ni.edu.uam.GimnasioAPI.nutricion;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * USDA FoodData Central (https://fdc.nal.usda.gov). Busca en las bases Foundation y SR Legacy,
 * que son alimentos genéricos analizados en laboratorio (no marcas). Clave gratis en
 * https://fdc.nal.usda.gov/api-key-signup; con DEMO_KEY funciona con límite bajo.
 *
 * Los resultados se guardan en memoria: "huevo" o "aguacate" se piden cientos de veces y
 * la cuota del proveedor es por hora.
 */
@Slf4j
public class BaseNutricionalUsda implements BaseNutricional {

    // Números de nutriente de USDA: 208 energía (kcal), 203 proteína, 205 carbohidratos, 204 grasa.
    // Foundation a veces trae la energía solo con factores Atwater: 957 (general) o 958 (específicos).
    private static final String ENERGIA = "208";
    private static final String ENERGIA_ATWATER_GENERAL = "957";
    private static final String ENERGIA_ATWATER_ESPECIFICO = "958";
    private static final String PROTEINA = "203";
    private static final String CARBOHIDRATOS = "205";
    private static final String GRASA = "204";
    private static final int MAXIMO_CACHE = 2000;

    private final RestClient restClient;
    private final ObjectMapper json;
    private final String apiKey;
    private final Map<String, Optional<Nutrientes100g>> cache = new ConcurrentHashMap<>();

    public BaseNutricionalUsda(String apiUrl, String apiKey, ObjectMapper json) {
        HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
        JdkClientHttpRequestFactory fabrica = new JdkClientHttpRequestFactory(http);
        fabrica.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder()
                .baseUrl(apiUrl == null ? "" : apiUrl.trim().replaceAll("/+$", ""))
                .requestFactory(fabrica)
                .build();
        this.apiKey = apiKey == null || apiKey.isBlank() ? "DEMO_KEY" : apiKey.trim();
        this.json = json;
    }

    @Override
    public Optional<Nutrientes100g> buscar(String termino) {
        String clave = normalizar(termino);
        if (clave.isEmpty()) return Optional.empty();
        Optional<Nutrientes100g> guardado = cache.get(clave);
        if (guardado != null) return guardado;

        Optional<Nutrientes100g> resultado;
        try {
            String respuesta = restClient.get()
                    .uri(u -> u.path("/foods/search")
                            .queryParam("query", clave)
                            .queryParam("dataType", "Foundation,SR Legacy")
                            .queryParam("pageSize", 5)
                            .queryParam("api_key", apiKey)
                            .build())
                    .retrieve()
                    .body(String.class);
            resultado = leer(respuesta);
        } catch (RestClientException e) {
            // Sin guardar en caché: un corte momentáneo no debe dejar el alimento "sin datos".
            log.warn("USDA FoodData Central no respondió para «{}»: {}", clave, e.getMessage());
            return Optional.empty();
        }
        if (cache.size() < MAXIMO_CACHE) cache.put(clave, resultado);
        return resultado;
    }

    /** El primer alimento de la búsqueda que tenga energía; USDA los ordena por relevancia. */
    Optional<Nutrientes100g> leer(String respuesta) {
        try {
            JsonNode alimentos = json.readTree(respuesta == null ? "" : respuesta).path("foods");
            for (JsonNode alimento : alimentos) {
                Double kcal = nutriente(alimento, ENERGIA);
                if (kcal == null) kcal = nutriente(alimento, ENERGIA_ATWATER_ESPECIFICO);
                if (kcal == null) kcal = nutriente(alimento, ENERGIA_ATWATER_GENERAL);
                if (kcal == null) continue;
                String descripcion = alimento.path("description").asString("");
                String referencia = (descripcion.length() > 150 ? descripcion.substring(0, 150) : descripcion)
                        + " (USDA " + alimento.path("fdcId").asString("") + ")";
                return Optional.of(new Nutrientes100g(
                        kcal,
                        valorOCero(nutriente(alimento, PROTEINA)),
                        valorOCero(nutriente(alimento, CARBOHIDRATOS)),
                        valorOCero(nutriente(alimento, GRASA)),
                        referencia));
            }
            return Optional.empty();
        } catch (JacksonException e) {
            log.warn("USDA FoodData Central devolvió algo que no es JSON: {}", e.getOriginalMessage());
            return Optional.empty();
        }
    }

    private static Double nutriente(JsonNode alimento, String numero) {
        for (JsonNode n : alimento.path("foodNutrients")) {
            if (numero.equals(n.path("nutrientNumber").asString(""))) {
                // La energía debe venir en kcal (hay entradas en kJ con el mismo número en otras bases).
                if (ENERGIA.equals(numero) && !"KCAL".equalsIgnoreCase(n.path("unitName").asString("KCAL"))) continue;
                JsonNode valor = n.path("value");
                if (valor.isNumber()) return valor.asDouble();
            }
        }
        return null;
    }

    private static double valorOCero(Double valor) {
        return valor == null ? 0 : valor;
    }

    static String normalizar(String termino) {
        if (termino == null) return "";
        String limpio = termino.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9 ,]", " ").replaceAll("\\s+", " ").strip();
        return limpio.length() > 80 ? limpio.substring(0, 80).strip() : limpio;
    }
}
