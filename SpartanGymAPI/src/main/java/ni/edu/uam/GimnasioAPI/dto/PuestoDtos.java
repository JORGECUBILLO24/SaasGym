package ni.edu.uam.GimnasioAPI.dto;

import java.util.List;
import java.util.UUID;

public final class PuestoDtos {

    private PuestoDtos() {
    }

    public record PuestoRequest(String nombre, String rol, List<String> permisos) {}

    public record PuestoResponse(UUID id, String nombre, String rol, List<String> permisos, int personas) {}

    /** roles: a cuáles se les puede dar. */
    public record PermisoResponse(String id, String nombre, List<String> roles) {}

    public record Puestos(List<PuestoResponse> puestos, List<PermisoResponse> permisos) {}

    /** todo: no tiene puesto, así que puede todo lo de su rol. */
    public record MisPermisos(boolean todo, String puesto, List<String> permisos) {}

    public record AsignarPuestoRequest(UUID puestoId) {}
}
