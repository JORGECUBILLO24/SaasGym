package ni.edu.uam.GimnasioAPI.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Contrato de /api/entrenamientos: subir series y leer la última vez, el récord y el historial. */
public final class EntrenamientoDtos {

    private EntrenamientoDtos() {
    }

    /**
     * Lo que el celular tiene pendiente de subir.
     *
     * @param socioId   de quién cree la app que son las series. No decide nada: si no es quien
     *                  tiene la sesión abierta, se rechaza todo
     * @param enviadoEn hora del celular al enviar, para detectar un reloj mal puesto
     */
    public record SincronizarRequest(UUID socioId, Instant enviadoEn, List<SesionRequest> sesiones) {
    }

    public record SesionRequest(UUID id, UUID rutinaId, Instant iniciadaEn, List<SerieRequest> series) {
    }

    /** Crear, corregir y borrar son lo mismo: el mismo id con la revisión siguiente. */
    public record SerieRequest(
            UUID id,
            Long ejercicioId,
            Integer numero,
            BigDecimal pesoKg,
            Integer repeticiones,
            Instant realizadaEn,
            Integer revision,
            Boolean eliminada
    ) {
    }

    /**
     * @param sesiones las que quedaron guardadas, con su día. Una sesión sin ninguna serie
     *                 aceptada no se crea y no aparece
     * @param series   un resultado por cada serie enviada, en el mismo orden
     */
    public record SincronizarResponse(List<SesionGuardada> sesiones, List<ResultadoSerie> series) {
    }

    public record SesionGuardada(UUID id, LocalDate fecha) {
    }

    public enum EstadoSerie {
        /** Se creó, corrigió o borró. */
        GUARDADA,
        /** Es un reintento: ya estaba igual. */
        YA_ESTABA,
        /** El servidor tiene otra versión igual o más nueva; viene en {@code serie}. */
        DESACTUALIZADA,
        /** Dato inválido; el motivo viene en {@code codigo} y {@code mensaje}. */
        RECHAZADA
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record ResultadoSerie(UUID id, EstadoSerie estado, String codigo, String mensaje, SerieGuardada serie) {

        public static ResultadoSerie de(UUID id, EstadoSerie estado) {
            return new ResultadoSerie(id, estado, null, null, null);
        }

        public static ResultadoSerie rechazada(UUID id, String codigo, String mensaje) {
            return new ResultadoSerie(id, EstadoSerie.RECHAZADA, codigo, mensaje, null);
        }

        public static ResultadoSerie desactualizada(SerieGuardada actual) {
            return new ResultadoSerie(actual.id(), EstadoSerie.DESACTUALIZADA, null, null, actual);
        }
    }

    /** La versión que tiene el servidor, con los mismos campos que se envían. */
    public record SerieGuardada(
            UUID id,
            Long ejercicioId,
            int numero,
            BigDecimal pesoKg,
            int repeticiones,
            Instant realizadaEn,
            int revision,
            boolean eliminada
    ) {
    }

    /** La última vez y el récord de cada ejercicio de las rutinas del socio que tenga historial. */
    public record ResumenResponse(List<ResumenEjercicio> ejercicios) {
    }

    /** @param record nulo en las máquinas asistidas: ahí más peso es más ayuda */
    public record ResumenEjercicio(Long ejercicioId, SesionDeEjercicio ultimaSesion, RecordPersonal record) {
    }

    /** Lo que se hizo de un solo ejercicio en una sesión, en orden y sin lo borrado. */
    public record SesionDeEjercicio(UUID id, LocalDate fecha, List<SerieAnotada> series) {
    }

    public record SerieAnotada(UUID id, int numero, BigDecimal pesoKg, int repeticiones, int revision) {
    }

    /** El mayor peso y, si empata, más repeticiones. Si se repite, vale la primera vez. */
    public record RecordPersonal(UUID serieId, BigDecimal pesoKg, int repeticiones, LocalDate fecha) {
    }
}
