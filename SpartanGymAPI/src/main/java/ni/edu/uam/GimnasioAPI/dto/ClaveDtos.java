package ni.edu.uam.GimnasioAPI.dto;

import java.time.OffsetDateTime;
import java.util.UUID;

public final class ClaveDtos {

    private ClaveDtos() {
    }

    public record ClaveRequest(String tipo, String nombre, UUID sucursalId, Boolean todasLasSucursales) {}

    /** clave solo viene al crearla: después no hay forma de volver a verla. */
    public record ClaveResponse(UUID id, String tipo, String nombre, UUID sucursalId, String sucursal, boolean todasLasSucursales,
                                String terminaEn, OffsetDateTime creadaEn, OffsetDateTime usadaEn, String clave) {}
}
