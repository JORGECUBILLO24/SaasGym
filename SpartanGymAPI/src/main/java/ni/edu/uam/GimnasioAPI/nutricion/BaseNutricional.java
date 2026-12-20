package ni.edu.uam.GimnasioAPI.nutricion;

import java.util.Optional;

/**
 * Base de composición de alimentos con valores por 100 g. La implementación usa USDA
 * FoodData Central, la referencia internacional que también usan las tablas de la FAO/INFOODS.
 */
public interface BaseNutricional {

    /** Valores por 100 g de un alimento de la base. */
    record Nutrientes100g(double kcal, double proteinaG, double carbohidratosG, double grasasG, String referencia) {
    }

    /**
     * Busca el alimento (en inglés, forma genérica: "avocado raw", "egg whole fried").
     * Vacío si no hay coincidencia o la base no responde: quien llama usa la estimación de la IA.
     */
    Optional<Nutrientes100g> buscar(String termino);
}
