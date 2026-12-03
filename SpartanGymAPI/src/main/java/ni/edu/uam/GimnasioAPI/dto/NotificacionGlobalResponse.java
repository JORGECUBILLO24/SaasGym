package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.models.Notificacion;

import java.time.LocalDateTime;
import java.util.UUID;

public record NotificacionGlobalResponse(
        UUID id,
        UUID gimnasioId,
        // Siempre nulo para avisos globales; se conserva para mantener el JSON histórico.
        Void usuario,
        String tipo,
        String titulo,
        String mensaje,
        Boolean leida,
        LocalDateTime fechaCreacion
) {
    public static NotificacionGlobalResponse desde(Notificacion notificacion) {
        return new NotificacionGlobalResponse(
                notificacion.getId(),
                notificacion.getGimnasioId(),
                null,
                notificacion.getTipo(),
                notificacion.getTitulo(),
                notificacion.getMensaje(),
                notificacion.getLeida(),
                notificacion.getFechaCreacion()
        );
    }
}
