package ni.edu.uam.GimnasioAPI.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Lo que se le rebaja cada mes a un cliente. Sin base ni Spring.
 *
 * @param hasta último día con descuento; null si no termina
 */
public record Descuento(String nombre, Tipo tipo, BigDecimal valor, LocalDate hasta) {

    /** PORCENTAJE va de más de 0 a 100; MONTO va en la moneda en que se le cobra. */
    public enum Tipo { PORCENTAJE, MONTO }

    public boolean vigente(LocalDate hoy) {
        return hasta == null || !hasta.isBefore(hoy);
    }

    /** Nunca más que el subtotal: nadie termina cobrando por ser cliente. */
    public BigDecimal rebaja(BigDecimal subtotal) {
        BigDecimal rebaja = tipo == Tipo.PORCENTAJE
                ? subtotal.multiply(valor).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP)
                : valor.setScale(2, RoundingMode.HALF_UP);
        return rebaja.min(subtotal);
    }

    /** Lo que se paga hoy. {@code descuento} puede ser null. */
    public static BigDecimal aplicar(BigDecimal subtotal, Descuento descuento, LocalDate hoy) {
        return descuento == null || !descuento.vigente(hoy) ? subtotal : subtotal.subtract(descuento.rebaja(subtotal));
    }

    /**
     * El último día con descuento de quien lo recibe por varios meses. Cuentan desde que se le acaba lo
     * que ya tiene pagado o de prueba: así los meses rebajados son meses que sí paga.
     *
     * @param venceEl null si no se le cobra
     */
    public static LocalDate hasta(Integer meses, LocalDate venceEl, LocalDate hoy) {
        if (meses == null) {
            return null;
        }
        LocalDate desde = venceEl == null || ReglaSuscripcion.suspendido(venceEl, hoy) ? hoy : venceEl;
        return desde.plusMonths(meses);
    }
}
