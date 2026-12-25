package ni.edu.uam.GimnasioAPI.dto;

import java.time.LocalDate;
import java.util.UUID;

public final class ClaseDtos {

    private ClaseDtos() {
    }

    /** @param diaSemana 1 es lunes y 7 domingo; {@code hora}, «18:00» */
    public record ClaseRequest(String nombre, String descripcion, String instructor, UUID sucursalId,
                               Integer diaSemana, String hora, Integer minutos, Integer cupo) {
    }

    public record ClaseResponse(UUID id, String nombre, String descripcion, String instructor, UUID sucursalId, String sucursal,
                                int diaSemana, String hora, int minutos, int cupo) {
    }

    /** Una clase en un día concreto. {@code miReserva}: la del socio que pregunta, o null. */
    public record Sesion(UUID claseId, LocalDate fecha, String nombre, String descripcion, String instructor, UUID sucursalId,
                         String sucursal, int diaSemana, String hora, int minutos, int cupo, int ocupados, boolean empezo, UUID miReserva) {
    }

    /** @param socioId solo lo manda el personal; el socio aparta para sí */
    public record ReservaRequest(LocalDate fecha, UUID socioId) {
    }

    public record Reserva(UUID id, UUID claseId, LocalDate fecha, UUID socioId, String socio, String telefono, Boolean asistio) {
    }

    public record AsistenciaClaseRequest(Boolean asistio) {
    }
}
