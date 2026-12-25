package ni.edu.uam.GimnasioAPI.dto;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/** Contrato de /api/objetivo-fisico (socio) y de la vista del entrenador. */
public final class ObjetivoFisicoDtos {

    private ObjetivoFisicoDtos() {
    }

    /**
     * Datos iniciales, objetivo y foto. Brazo y cintura son opcionales.
     *
     * @param objetivo BAJAR_PESO, GANAR_MUSCULO o CUERPO_ATLETICO
     * @param foto     data URL de una foto de cuerpo entero; se analiza y se descarta
     */
    public record ObjetivoFisicoRequest(
            Double alturaCm, Double pesoKg, Integer edad, String sexo, String actividad,
            Double brazoCm, Double cinturaCm, String objetivo, String foto
    ) {
    }

    /** Lo que la IA observó en la foto. El entrenador lo lee como texto: nunca ve la foto. */
    public record AnalisisFoto(String observaciones, List<String> zonasPrioritarias) {
    }

    public record ObjetivoFisicoResponse(
            UUID id,
            LocalDateTime fecha,
            String objetivo,
            double alturaCm,
            double pesoKg,
            int edad,
            String sexo,
            String actividad,
            Double brazoCm,
            Double cinturaCm,
            double imc,
            String categoriaImc,
            double pesoSaludableMinKg,
            double pesoSaludableMaxKg,
            Double indiceCinturaAltura,
            String riesgoCintura,
            double grasaCorporalPct,
            String metodoGrasa,
            Double grasaFotoPct,
            String categoriaGrasa,
            double masaMagraKg,
            int metabolismoBasalKcal,
            int gastoDiarioKcal,
            Integer caloriasObjetivoKcal,
            Integer proteinaG,
            Integer carbohidratosG,
            Integer grasasG,
            boolean conFoto,
            AnalisisFoto analisisFoto,
            List<String> avisos,
            String descargo
    ) {
    }

    /** El objetivo del socio y si el entrenador ya le dio una rutina después de registrarlo. */
    public record EstadoObjetivoResponse(
            boolean iaDisponible,
            ObjetivoFisicoResponse ultimo,
            boolean rutinaAsignada,
            /** En lugar de `ultimo`, cuando con ese peso no corresponde ninguna meta. */
            String recomendacion,
            /** Si el plan vigente del socio abre el análisis con foto. */
            boolean fotoIncluidaEnPlan
    ) {
    }

    /** Vista del entrenador: los mismos datos, sin foto, y el estado de la rutina. */
    public record ObjetivoSocioEntrenadorResponse(
            UUID socioId,
            ObjetivoFisicoResponse objetivo,
            boolean rutinaAsignada,
            OffsetDateTime fechaUltimaRutina
    ) {
    }
}
