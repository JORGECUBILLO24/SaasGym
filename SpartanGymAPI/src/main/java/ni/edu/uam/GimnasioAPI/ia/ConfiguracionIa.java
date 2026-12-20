package ni.edu.uam.GimnasioAPI.ia;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * Proveedor de IA para Comidas y Mi objetivo, elegido con variables:
 * <ul>
 *   <li>IA_API_URL: base de la API compatible con OpenAI (por defecto Groq, que tiene plan gratis).</li>
 *   <li>IA_API_KEY: clave del proveedor. Sin ella el apartado funciona, pero sin IA.</li>
 *   <li>IA_MODELO: modelo con visión.</li>
 * </ul>
 * Para ponerlo en venta basta con pasar a un plan pago o a otro proveedor: cambian las variables, no el código.
 */
@Slf4j
@Configuration
public class ConfiguracionIa {

    public static final String URL_POR_DEFECTO = "https://api.groq.com/openai/v1";
    public static final String MODELO_POR_DEFECTO = "qwen/qwen3.8-27b";

    @Bean
    public AnalizadorVision analizadorVision(
            @Value("${app.ia.api-url:" + URL_POR_DEFECTO + "}") String apiUrl,
            @Value("${app.ia.api-key:}") String apiKey,
            @Value("${app.ia.modelo:" + MODELO_POR_DEFECTO + "}") String modelo,
            ObjectMapper json
    ) {
        AnalizadorVision analizador = new AnalizadorVisionOpenAi(apiUrl, apiKey, modelo, json);
        if (analizador.estaConfigurado()) {
            log.info("Análisis con IA activo: {}", analizador.nombre());
        } else {
            log.warn("Análisis con IA no configurado (falta IA_API_KEY): comidas por foto desactivadas y el objetivo se calcula solo con las medidas.");
        }
        return analizador;
    }
}
