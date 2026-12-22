package ni.edu.uam.GimnasioAPI.util;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Cuándo vence y en qué estado está la suscripción de un gimnasio. Sin base ni Spring: solo fechas.
 *
 * <p>El vencimiento es el <b>último día pagado</b> (o el último de la prueba): ese día el gimnasio
 * trabaja normal. Los tres siguientes son de margen y al cuarto queda suspendido:
 *
 * <pre>
 *   faltan 8 o más   faltan 7 a 0   pasaron 1 a 3   pasaron 4 o más
 *   AL_DIA/PRUEBA    POR_VENCER     VENCIDO         SUSPENDIDO_POR_PAGO
 * </pre>
 *
 * <p>El estado no se guarda: se calcula con la fecha de hoy en el gimnasio ({@link FechaNegocio}).
 * En el plan gratis de Render la API se duerme, y una tarea nocturna no correría.
 */
public final class ReglaSuscripcion {

    public static final int DIAS_DE_AVISO = 7;
    public static final int DIAS_DE_MARGEN = 3;
    public static final int DIAS_PARA_BAJA = 30;
    public static final int DIAS_DE_PRUEBA = 30;

    private ReglaSuscripcion() {
    }

    public enum Estado { SIN_COBRO, PRUEBA, AL_DIA, POR_VENCER, VENCIDO, SUSPENDIDO_POR_PAGO }

    /** Lo que decide la plataforma; el estado sale de aquí y de la fecha. */
    public enum Modalidad { SIN_COBRO, PRUEBA, COBRO }

    /** @param venceEl último día con servicio pagado o de prueba; null solo si no se cobra */
    public record Vigencia(Modalidad modalidad, LocalDate venceEl) {}

    public enum TipoMovimiento { VIGENCIA, DIAS, PAGO }

    /**
     * Algo que movió el vencimiento.
     *
     * @param modalidad solo en VIGENCIA
     * @param venceEl   solo en VIGENCIA: la fecha que se fijó a mano
     * @param cantidad  días o meses que suma
     * @param desde     el día desde el que cuenta, si el gimnasio estaba sin servicio o sin cobro;
     *                  null si se suma al vencimiento que tenía
     * @param anulado   solo en PAGO
     */
    public record Movimiento(TipoMovimiento tipo, Modalidad modalidad, LocalDate venceEl, int cantidad,
                             LocalDate desde, boolean anulado) {

        public static Movimiento vigencia(Modalidad modalidad, LocalDate venceEl) {
            return new Movimiento(TipoMovimiento.VIGENCIA, modalidad, venceEl, 0, null, false);
        }

        public static Movimiento dias(int dias, LocalDate desde) {
            return new Movimiento(TipoMovimiento.DIAS, null, null, dias, desde, false);
        }

        public static Movimiento pago(int meses, LocalDate desde, boolean anulado) {
            return new Movimiento(TipoMovimiento.PAGO, null, null, meses, desde, anulado);
        }
    }

    public static Estado estado(Modalidad modalidad, LocalDate venceEl, LocalDate hoy) {
        if (modalidad == Modalidad.SIN_COBRO || venceEl == null) {
            return Estado.SIN_COBRO;
        }
        if (suspendido(venceEl, hoy)) {
            return Estado.SUSPENDIDO_POR_PAGO;
        }
        long faltan = diasRestantes(venceEl, hoy);
        if (faltan < 0) {
            return Estado.VENCIDO;
        }
        if (faltan <= DIAS_DE_AVISO) {
            return Estado.POR_VENCER;
        }
        return modalidad == Modalidad.PRUEBA ? Estado.PRUEBA : Estado.AL_DIA;
    }

    /** Sin fecha no hay cobro, y sin cobro nadie se suspende. */
    public static boolean suspendido(LocalDate venceEl, LocalDate hoy) {
        return venceEl != null && !hoy.isBefore(primerDiaSuspendido(venceEl));
    }

    /** Negativo si ya venció. */
    public static long diasRestantes(LocalDate venceEl, LocalDate hoy) {
        return ChronoUnit.DAYS.between(hoy, venceEl);
    }

    public static LocalDate primerDiaSuspendido(LocalDate venceEl) {
        return venceEl.plusDays(DIAS_DE_MARGEN + 1L);
    }

    /**
     * Cuándo quedó sin servicio uno que está suspendido: la medianoche en que se acabó el margen; o el
     * momento del cambio, si se puso una fecha que ya había pasado, porque hasta entonces trabajó.
     */
    public static Instant inicioSuspension(LocalDate venceEl, Instant vigenciaCambiadaEn, ZoneId zona) {
        Instant porFecha = primerDiaSuspendido(venceEl).atStartOfDay(zona).toInstant();
        return porFecha.isAfter(vigenciaCambiadaEn) ? porFecha : vigenciaCambiadaEn;
    }

    public static LocalDate suspendidoDesde(LocalDate venceEl, Instant vigenciaCambiadaEn, ZoneId zona) {
        return inicioSuspension(venceEl, vigenciaCambiadaEn, zona).atZone(zona).toLocalDate();
    }

    /** Solo es una marca para la plataforma: no borra ni apaga nada. */
    public static boolean porDarDeBaja(LocalDate suspendidoDesde, LocalDate hoy) {
        return suspendidoDesde != null && !hoy.isBefore(suspendidoDesde.plusDays(DIAS_PARA_BAJA));
    }

    /**
     * El vencimiento, repasando en orden todo lo que lo movió. Al anular un pago se repasa sin él, y
     * los pagos posteriores y los días de regalo conservan lo suyo.
     *
     * <p>Los meses se suman todos juntos sobre el mismo día: uno que vence el 31 de enero y paga dos
     * veces llega al 31 de marzo, aunque en el medio haya vencido el 28 de febrero.
     */
    public static Vigencia calcular(List<Movimiento> movimientos) {
        Modalidad modalidad = Modalidad.SIN_COBRO;
        LocalDate base = null;
        int meses = 0;
        LocalDate reinicioAnulado = null;

        for (Movimiento movimiento : movimientos) {
            if (movimiento.tipo() == TipoMovimiento.VIGENCIA) {
                modalidad = movimiento.modalidad();
                base = movimiento.venceEl();
                meses = 0;
                reinicioAnulado = null;
                continue;
            }
            if (movimiento.anulado()) {
                if (movimiento.desde() != null) {
                    reinicioAnulado = movimiento.desde();
                }
                continue;
            }
            // Si el pago que reactivó se anuló, lo que vino después igual cuenta desde ese día: el
            // gimnasio volvió a trabajar entonces. Contarlo desde antes lo dejaría en el pasado.
            LocalDate desde = movimiento.desde() != null ? movimiento.desde() : reinicioAnulado;
            reinicioAnulado = null;
            if (desde != null) {
                base = desde;
                meses = 0;
            }
            if (movimiento.tipo() == TipoMovimiento.PAGO) {
                modalidad = Modalidad.COBRO;
                meses += movimiento.cantidad();
            } else if (base != null) {
                base = base.plusMonths(meses).plusDays(movimiento.cantidad());
                meses = 0;
            }
        }
        if (modalidad == Modalidad.SIN_COBRO || base == null) {
            return new Vigencia(Modalidad.SIN_COBRO, null);
        }
        return new Vigencia(modalidad, base.plusMonths(meses));
    }
}
