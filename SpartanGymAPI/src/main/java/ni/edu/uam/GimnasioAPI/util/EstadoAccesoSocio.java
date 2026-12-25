package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;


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
     * Si la entrada con QR dejaría pasar hoy a este socio: membresía "Activa" que no venció, cuenta
     * no desactivada, sin congelar y acceso no suspendido. Es la misma regla que AsistenciaService.decidirAcceso;
     * "Socios activos" cuenta con ella para no prometer un acceso que el QR luego niega.
     */
    public static boolean puedeEntrar(MembresiaSocio membresia) {
        if (membresia == null || !"Activa".equals(membresia.getEstado()) || membresia.getSocio() == null) {
            return false;
        }
        var socio = membresia.getSocio();
        if (socio.getUsuario() != null && !Boolean.TRUE.equals(socio.getUsuario().getActivo())) {
            return false;
        }
        if ("Suspendido".equalsIgnoreCase(socio.getEstadoAcceso()) || socio.congeladoEl(FechaNegocio.hoy())) {
            return false;
        }
        return membresia.getFechaVencimiento() == null || !membresia.getFechaVencimiento().isBefore(FechaNegocio.hoy());
    }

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
            return membresiaActiva.getSocio() != null && membresiaActiva.getSocio().congeladoEl(FechaNegocio.hoy()) ? "Congelado" : "Activo";
        }
        return tuvoMembresia || membresiaActiva != null ? "Inactivo" : PENDIENTE_PRIMER_PAGO;
    }
}
