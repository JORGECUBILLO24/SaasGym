package ni.edu.uam.GimnasioAPI.dto;

import java.util.UUID;

/** {@code quitarEntrenador} confirma que el entrenador de otra sucursal deja de estar asignado. */
public record CambiarSucursalSocioRequest(UUID sucursalId, boolean quitarEntrenador) {
}
