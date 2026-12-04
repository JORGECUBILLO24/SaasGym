package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.models.Notificacion;

import java.time.LocalDateTime;
import java.util.UUID;

public record NotificacionOperacionResponse(
        UUID id,
        String tipo,
        String titulo,
        String mensaje,
        Boolean leida,
        LocalDateTime fechaCreacion
) {
    public static NotificacionOperacionResponse desde(Notificacion notificacion) {
        return desde(notificacion, Boolean.TRUE.equals(notificacion.getLeida()));
    }

    public static NotificacionOperacionResponse desde(Notificacion notificacion, boolean leida) {
        return new NotificacionOperacionResponse(
                notificacion.getId(),
                notificacion.getTipo(),
                notificacion.getTitulo(),
                notificacion.getMensaje(),
                leida,
                notificacion.getFechaCreacion()
        );
    }
}
