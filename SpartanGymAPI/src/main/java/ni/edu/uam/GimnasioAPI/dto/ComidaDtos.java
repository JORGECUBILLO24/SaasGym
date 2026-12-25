package ni.edu.uam.GimnasioAPI.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** Contrato de /api/comidas: foto, confirmación de cantidades y diario del día. */
public final class ComidaDtos {

    private ComidaDtos() {
    }

    /** @param foto data URL de la foto del plato */
    public record AnalizarComidaRequest(String foto) {
    }

    /**
     * Ingrediente que la IA vio en la foto, con la pregunta que se le hace al socio y los
     * valores por 100 g (de USDA si hubo coincidencia; si no, la estimación de la IA).
     *
     * @param unidad G (gramos) o UNIDAD (huevos, tortillas...)
     * @param fuente USDA o ESTIMADO
     */
    public record IngredientePropuesto(
            String nombre,
            String nombreIngles,
            String unidad,
            double cantidadEstimada,
            double gramosPorUnidad,
            String pregunta,
            double kcal100g,
            double proteina100g,
            double carbohidratos100g,
            double grasas100g,
            String fuente,
            String referencia
    ) {
    }

    /** Lo que se ve en la foto. No se guarda nada hasta que el socio confirma las cantidades. */
    public record PropuestaComidaResponse(
            String nombreSugerido,
            String confianza,
            List<IngredientePropuesto> ingredientes,
            int analisisRestantesHoy
    ) {
    }

    /**
     * Cantidad confirmada por el socio. Los valores por 100 g se mandan de vuelta solo como
     * respaldo: el servidor vuelve a buscar el alimento en USDA y solo usa estos si no está.
     */
    public record IngredienteRequest(
            String nombre,
            String nombreIngles,
            String unidad,
            Double cantidad,
            Double gramosPorUnidad,
            Double kcal100g,
            Double proteina100g,
            Double carbohidratos100g,
            Double grasas100g
    ) {
    }

    /**
     * @param pesada true si pesó la comida; false si dio cantidades aproximadas
     * @param fecha  día del diario donde se guarda (el que el socio tiene elegido); null = hoy
     */
    public record RegistrarComidaRequest(String nombre, Boolean pesada, Boolean conFoto, List<IngredienteRequest> ingredientes,
                                         LocalDate fecha) {
        public RegistrarComidaRequest(String nombre, Boolean pesada, Boolean conFoto, List<IngredienteRequest> ingredientes) {
            this(nombre, pesada, conFoto, ingredientes, null);
        }
    }

    /** Un día del calendario de comidas: lo que se comió frente a la meta (para la tira de días). */
    public record DiaComidasResponse(LocalDate fecha, int caloriasKcal, int comidas, Integer porcentaje) {
    }

    public record IngredienteResponse(
            String nombre,
            double cantidad,
            String unidad,
            double gramos,
            double caloriasKcal,
            double proteinaG,
            double carbohidratosG,
            double grasasG,
            String fuente,
            String referencia
    ) {
    }

    /** @param aportePct porcentaje de la meta del día que aporta esta comida (null sin meta) */
    public record ComidaResponse(
            UUID id,
            LocalDate fecha,
            LocalDateTime hora,
            String nombre,
            boolean pesada,
            boolean conFoto,
            int caloriasKcal,
            double proteinaG,
            double carbohidratosG,
            double grasasG,
            Integer aportePct,
            List<IngredienteResponse> ingredientes
    ) {
    }

    /**
     * El día frente a la meta del objetivo físico. Si se pasa de la meta: el excedente y la
     * grasa equivalente (7,7 kcal por gramo de tejido adiposo).
     *
     * @param metaKcal null si el socio todavía no registró su objetivo
     */
    public record ResumenDiaResponse(
            LocalDate fecha,
            Integer metaKcal,
            int consumidasKcal,
            Integer restantesKcal,
            Integer porcentaje,
            int excedenteKcal,
            double grasaExcedenteG,
            String objetivo,
            Integer metaProteinaG,
            Integer metaCarbohidratosG,
            Integer metaGrasasG,
            double proteinaG,
            double carbohidratosG,
            double grasasG,
            boolean iaDisponible,
            int analisisRestantesHoy,
            List<ComidaResponse> comidas,
            String descargo,
            /** Si el plan vigente del socio abre Comidas. */
            boolean incluidaEnPlan
    ) {
    }
}
