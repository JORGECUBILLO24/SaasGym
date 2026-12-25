package ni.edu.uam.GimnasioAPI.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SocioResponse {
    private UUID id;
    private String nombres;
    private String apellidos;
    private String email;
    private String telefono;
    private String cedula;
    private String direccion;
    private UUID sucursalId;
    private String sucursal;
    private String estadoAcceso;
    private String fotoUrl;
    private String tipoMembresia;
    private String estadoMembresia;
    private LocalDate fechaVencimiento;
    private Integer tipoMembresiaSiguienteId;
    private String tipoMembresiaSiguiente;
    private UUID entrenadorAsignadoId;
    private String entrenadorAsignado;
    /** Solo si hoy está congelado. */
    private LocalDate congeladoHasta;
}
