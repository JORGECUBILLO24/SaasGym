package ni.edu.uam.GimnasioAPI.dto;

/**
 * HU-08: datos editables de un socio. Se envían todos; teléfono, dirección y cédula vacíos se
 * guardan como "sin dato".
 */
public record ActualizarSocioRequest(
        String nombres,
        String apellidos,
        String email,
        String telefono,
        String direccion,
        String cedula
) {}
