package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;

import java.time.LocalDate;

/**
 * Estado de acceso que se le MUESTRA al socio y al personal. La columna estado_acceso puede
 * quedar desfasada (datos viejos, el vencimiento nocturno aún no corrió), y entonces la app
 * decía "Activo" arriba y "Sin Membresía Activa" abajo. Se deriva con la misma regla que usa
 * la entrada (AsistenciaService.decidirAcceso): la suspensión manda; si no, decide la membresía.
 * Un socio que nunca tuvo membresía no está "Inactivo" sino pendiente de su primer pago (HU-06).
 */
public final class EstadoAccesoSocio {

    public static final String PENDIENTE_PRIMER_PAGO = "Pendiente de primer pago";

    private EstadoAccesoSocio() {}

    /**
     * @param tuvoMembresia si el socio tuvo alguna membresía alguna vez (activa, vencida o renovada).
     */
    public static String visible(String estadoGuardado, MembresiaSocio membresiaActiva, boolean tuvoMembresia) {
        if ("Suspendido".equalsIgnoreCase(estadoGuardado)) {
            return "Suspendido";
        }
        boolean vigente = membresiaActiva != null
                && (membresiaActiva.getFechaVencimiento() == null
                || !membresiaActiva.getFechaVencimiento().isBefore(FechaNegocio.hoy()));
        if (vigente) {
            return "Activo";
        }
        return tuvoMembresia || membresiaActiva != null ? "Inactivo" : PENDIENTE_PRIMER_PAGO;
    }
}
