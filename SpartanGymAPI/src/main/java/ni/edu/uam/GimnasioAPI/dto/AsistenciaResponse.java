package ni.edu.uam.GimnasioAPI.dto;

import lombok.Builder;
import lombok.Data;
import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

import java.util.UUID;
import java.time.OffsetDateTime;

/**
 * Asistencia tal como la ve el cliente. Antes el endpoint devolvía la entidad JPA, que
 * arrastraba Socio -> Usuario (email, foto, hash de contraseña) y el hash interno del QR.
 */
@Data
@Builder
public class AsistenciaResponse {
    private UUID id;
    private UUID socioId;
    private String socio;
    private OffsetDateTime fechaHora;
    /** Decisión de acceso de esa entrada: Permitido, Sin membresia, Suspendido o Denegado (null en entradas antiguas). */
    private String estado;
    private String mensaje;
    /** Ya había entrado hoy: no se contó otra asistencia. */
    private boolean reingreso;

    public static AsistenciaResponse desde(Asistencia asistencia) {
        return AsistenciaResponse.builder()
                .id(asistencia.getId())
                .socioId(asistencia.getSocio().getUsuarioId())
                .socio(asistencia.getSocio().getNombres() + " " + asistencia.getSocio().getApellidos())
                .fechaHora(FechaNegocio.enElGimnasio(asistencia.getFechaHora()))
                .estado(asistencia.getEstadoAcceso())
                .build();
    }
}
