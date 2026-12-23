package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.models.Notificacion;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

import java.util.UUID;
import java.time.OffsetDateTime;

public record NotificacionGlobalResponse(
        UUID id,
        UUID gimnasioId,
        // Siempre nulo para avisos globales; se conserva para mantener el JSON histórico.
        Void usuario,
        String tipo,
        String titulo,
        String mensaje,
        Boolean leida,
        OffsetDateTime fechaCreacion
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
                FechaNegocio.enElGimnasio(notificacion.getFechaCreacion())
        );
    }
}
