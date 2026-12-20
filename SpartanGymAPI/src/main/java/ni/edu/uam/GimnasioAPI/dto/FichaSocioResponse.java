package ni.edu.uam.GimnasioAPI.dto;

import java.time.LocalDate;
import java.util.List;

/**
 * HU-07: lo que recepción necesita ver al atender a un socio, en una sola consulta: sus datos,
 * su membresía vigente (si tiene), sus últimas asistencias, de la más reciente a la más vieja,
 * y su racha de asistencia con las recompensas que ya alcanzó.
 */
public record FichaSocioResponse(
        SocioResponse socio,
        Membresia membresia,
        List<AsistenciaResponse> ultimasAsistencias,
        RachaDtos.RachaRecepcion racha
) {
    /** Membresía activa; null si no tiene ninguna. diasRestantes cuenta el día de hoy como 0. */
    public record Membresia(String tipo, LocalDate fechaInicio, LocalDate fechaVencimiento, long diasRestantes) {}
}
