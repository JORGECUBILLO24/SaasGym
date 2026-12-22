package ni.edu.uam.GimnasioAPI.dto;

import java.time.Instant;
import java.util.UUID;

public record RegistroGimnasioResponse(
        UUID gimnasioId,
        String nombreComercial,
        String slug,
        String correoAdministrador,
        UUID administradorId,
        UUID sucursalPrincipalId,
        String enlaceAcceso,
        Instant enlaceVence
) {

    /** Sin el enlace: quien lo tenga entra a la cuenta. */
    @Override
    public String toString() {
        return "RegistroGimnasioResponse[gimnasioId=" + gimnasioId + ", slug=" + slug + "]";
    }
}
