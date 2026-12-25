package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.SuscripcionResumen;

import java.time.Instant;
import java.util.UUID;

/**
 * Un gimnasio visto desde la plataforma: solo cifras. Aquí no se agrega nada que identifique a un
 * socio o a un empleado.
 *
 * @param activo             false = suspendido a mano. La suspensión por pago va aparte, en {@code suscripcion}
 * @param sociosConAccesoHoy los que hoy pueden entrar con su QR, si el gimnasio no está suspendido
 * @param ultimaActividad    último pago confirmado o asistencia; null si todavía no hay
 * @param suspendidoManual   lo contrario de {@code activo}, para no confundirlo con la suspensión por pago
 * @param plan               nombre del plan que tiene; null si no tiene, y entonces no tiene límites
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
        Instant ultimaActividad,
        boolean suspendidoManual,
        SuscripcionResumen suscripcion,
        String plan
) {}
