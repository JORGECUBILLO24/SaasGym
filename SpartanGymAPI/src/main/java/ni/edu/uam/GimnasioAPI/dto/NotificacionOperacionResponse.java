package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.models.Notificacion;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

import java.util.UUID;
import java.time.OffsetDateTime;

public record NotificacionOperacionResponse(
        UUID id,
        String tipo,
        String titulo,
        String mensaje,
        Boolean leida,
        OffsetDateTime fechaCreacion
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
                FechaNegocio.enElGimnasio(notificacion.getFechaCreacion())
        );
    }
}
