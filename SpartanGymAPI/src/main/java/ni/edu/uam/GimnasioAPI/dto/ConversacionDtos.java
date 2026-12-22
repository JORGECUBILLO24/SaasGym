package ni.edu.uam.GimnasioAPI.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ConversacionDtos {
    private ConversacionDtos() {}

    public record ConversacionResponse(
            UUID id,
            UUID socioId,
            String socioNombre,
            UUID entrenadorId,
            String entrenadorNombre,
            boolean activa,
            Instant creadaEn,
            Instant ultimoMensajeEn,
            String ultimoMensaje,
            long noLeidos
    ) {}

    public record MensajeResponse(
            UUID id,
            UUID autorId,
            String autorRol,
            String texto,
            Instant enviadoEn,
            Instant leidoEn
    ) {}

    public record EnviarMensajeRequest(String texto) {}

    /** Los mensajes que de verdad se vieron en pantalla: ningún otro queda como leído. */
    public record MarcarLeidosRequest(
            @NotNull(message = "Indica qué mensajes se mostraron.")
            @Size(max = 500, message = "Marca hasta 500 mensajes a la vez.")
            List<UUID> mensajeIds
    ) {}

    public record AsignarEntrenadorRequest(UUID entrenadorId) {}
    public record NoLeidosResponse(long total) {}
}
