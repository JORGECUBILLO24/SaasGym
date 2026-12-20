package ni.edu.uam.GimnasioAPI.dto;

import java.util.List;
import java.util.UUID;

/** Contrato de /api/rachas: la racha del socio y las recompensas que define el admin. */
public final class RachaDtos {

    private RachaDtos() {
    }

    /** @param tipo DESCUENTO (requiere porcentaje), PREMIO o MENSAJE */
    public record RecompensaRequest(Integer dias, String titulo, String descripcion, String tipo, Integer porcentaje, Boolean activa) {
    }

    public record RecompensaResponse(UUID id, int dias, String titulo, String descripcion, String tipo, Integer porcentaje, boolean activa) {
    }

    /** Una recompensa vista por el socio: si ya la alcanzó con su racha actual. */
    public record RecompensaSocio(RecompensaResponse recompensa, boolean alcanzada, int diasFaltantes) {
    }

    /**
     * La racha del socio, calculada con sus asistencias: los días que entró desde que empezó.
     * Se gana con una semana de ir (antes vale 0 y diasParaEncender dice cuántos días faltan) y se
     * pierde al llegar a faltasPermitidasMes días sin ir dentro del mismo mes.
     * descuentoVigente es el mayor descuento ganado, el que se aplica al renovar (null si no hay).
     *
     * @param nivel     APAGADA (0), ENCENDIDA (1-14), EPICA (15-29) o LEGENDARIA (30 o más)
     * @param siguiente la próxima recompensa por alcanzar; null si no hay reglas o ya las tiene todas
     */
    public record MiRachaResponse(
            int racha,
            boolean fueHoy,
            int mejorRacha,
            String nivel,
            List<RecompensaSocio> recompensas,
            RecompensaSocio siguiente,
            int faltasMes,
            int faltasPermitidasMes,
            int diasParaEncender,
            RecompensaResponse descuentoVigente
    ) {
    }

    /** Día en que el gimnasio cierra; no cuenta como falta para la racha. */
    public record DiaCierreRequest(java.time.LocalDate fecha, String motivo) {
    }

    public record DiaCierreResponse(UUID id, java.time.LocalDate fecha, String motivo) {
    }

    /**
     * La racha de un socio vista por recepción en su ficha: los días seguidos, las recompensas
     * que ya alcanzó (por ejemplo, un descuento que recepción aplica al cobrar) y la siguiente.
     */
    public record RachaRecepcion(
            int racha,
            boolean fueHoy,
            int mejorRacha,
            String nivel,
            List<RecompensaResponse> alcanzadas,
            RecompensaSocio siguiente,
            int faltasMes,
            int faltasPermitidasMes,
            int diasParaEncender
    ) {
    }
}
