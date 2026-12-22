package ni.edu.uam.GimnasioAPI.dto;

import java.time.Instant;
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
    public record AsignarEntrenadorRequest(UUID entrenadorId) {}
    public record NoLeidosResponse(long total) {}
}
