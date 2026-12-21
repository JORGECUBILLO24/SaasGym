package ni.edu.uam.GimnasioAPI.dto;

/** HU-37: lo que el socio puede cambiar de sí mismo desde la app. Nombre y cédula los corrige recepción. */
public record ContactoSocioRequest(
        String email,
        String telefono,
        String direccion,
        /** Solo hace falta si cambia el correo. */
        String passwordActual
) {}
