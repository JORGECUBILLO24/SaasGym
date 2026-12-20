package ni.edu.uam.GimnasioAPI.nutricion;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.ObjectMapper;

/**
 * Base nutricional para calcular las calorías de las comidas:
 * <ul>
 *   <li>USDA_API_URL: por defecto https://api.nal.usda.gov/fdc/v1.</li>
 *   <li>USDA_API_KEY: clave gratis de FoodData Central. Sin ella se usa DEMO_KEY (pocas consultas por hora).</li>
 * </ul>
 */
@Slf4j
@Configuration
public class ConfiguracionNutricion {

    public static final String URL_POR_DEFECTO = "https://api.nal.usda.gov/fdc/v1";

    @Bean
    public BaseNutricional baseNutricional(
            @Value("${app.nutricion.usda-url:" + URL_POR_DEFECTO + "}") String url,
            @Value("${app.nutricion.usda-api-key:}") String apiKey,
            ObjectMapper json
    ) {
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("USDA_API_KEY no configurada: las calorías se calculan con DEMO_KEY (límite bajo por hora).");
        }
        return new BaseNutricionalUsda(url, apiKey, json);
    }
}
