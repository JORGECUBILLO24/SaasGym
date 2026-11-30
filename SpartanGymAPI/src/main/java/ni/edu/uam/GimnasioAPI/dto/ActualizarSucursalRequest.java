package ni.edu.uam.GimnasioAPI.dto;

import lombok.Data;

import java.util.UUID;

@Data
public class ActualizarSucursalRequest {
    /** null deja al empleado sin sucursal fija. */
    private UUID sucursalId;
}
