package ni.edu.uam.GimnasioAPI.dto;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.util.UUID;
import java.time.OffsetDateTime;

@Data
@Builder
public class AsistenciaQrValidationResponse {
    private UUID id;
    private UUID sessionId;
    private UUID socioId;
    private String socio;
    /** Foto de perfil que el socio subio desde la app (para la pantalla de la entrada). */
    private String fotoUrl;
    private String membresia;
    private String tipoMembresia;
    private String estadoAcceso;
    private LocalDate fechaVencimiento;
    private String estado;
    private OffsetDateTime fechaHora;
    private String mensaje;
    /** Ya había entrado hoy: no se contó otra asistencia. */
    private boolean reingreso;
}
