package ni.edu.uam.GimnasioAPI.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Un gimnasio visto desde la plataforma: solo cifras. Aquí no se agrega nada que identifique a un
 * socio o a un empleado.
 *
 * @param sociosConAccesoHoy los que hoy pueden entrar con su QR
 * @param ultimaActividad    último pago confirmado o asistencia; null si todavía no hay
 */
public record GimnasioPlataformaResponse(
        UUID id,
        String nombre,
        String slug,
        String moneda,
        boolean activo,
        Instant fechaAlta,
        long sucursales,
        long sociosRegistrados,
        long sociosConAccesoHoy,
        Instant ultimaActividad
) {}
