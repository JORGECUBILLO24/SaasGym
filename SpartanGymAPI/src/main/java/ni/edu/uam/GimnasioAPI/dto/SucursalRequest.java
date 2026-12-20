package ni.edu.uam.GimnasioAPI.dto;

import lombok.Data;

@Data
public class SucursalRequest {
    private String nombre;
    private String ubicacion;
    private String telefono;
    private Integer capacidad;
    private String horarioApertura;
    private String horarioCierre;
    /** Días que abre (LU..DO); null = toda la semana. */
    private java.util.List<String> diasAtencion;
    private String estado;
    private Boolean principal;
}
