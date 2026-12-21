package ni.edu.uam.GimnasioAPI.dto;

import lombok.Data;
import lombok.ToString;

import java.util.UUID;

@Data
public class ActualizarPerfilRequest {
    private String nombres;
    private String apellidos;
    private String email;
    /** Solo hace falta si cambia el correo. */
    @ToString.Exclude
    private String passwordActual;
    private String telefono;
    private String especialidad;
    private UUID sucursalId;
}
