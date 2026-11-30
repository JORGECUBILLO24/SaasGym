package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;

import java.time.LocalDate;

/**
 * Estado de acceso que se le MUESTRA al socio y al personal. La columna estado_acceso puede
 * quedar desfasada (datos viejos, el vencimiento nocturno aún no corrió), y entonces la app
 * decía "Activo" arriba y "Sin Membresía Activa" abajo. Se deriva con la misma regla que usa
 * la entrada (AsistenciaService.decidirAcceso): la suspensión manda; si no, decide la membresía.
 */
public final class EstadoAccesoSocio {

    private EstadoAccesoSocio() {}

    public static String visible(String estadoGuardado, MembresiaSocio membresiaActiva) {
        if ("Suspendido".equalsIgnoreCase(estadoGuardado)) {
            return "Suspendido";
        }
        boolean vigente = membresiaActiva != null
                && (membresiaActiva.getFechaVencimiento() == null
                || !membresiaActiva.getFechaVencimiento().isBefore(LocalDate.now()));
        return vigente ? "Activo" : "Inactivo";
    }
}
