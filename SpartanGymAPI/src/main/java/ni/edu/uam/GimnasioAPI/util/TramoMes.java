package ni.edu.uam.GimnasioAPI.util;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Lo que va del mes en el calendario del gimnasio y el mismo tramo del mes anterior.
 *
 * Con hoy = 21 de diciembre: 1–21 de diciembre contra 1–21 de noviembre. Si el mes anterior es
 * más corto, el tramo termina en su último día: con hoy = 31 de marzo se compara contra todo
 * febrero (28 o 29 días). Los días se cuentan completos, de 00:00 a 23:59:59 del gimnasio.
 */
public record TramoMes(LocalDate inicio, LocalDate fin, LocalDate inicioAnterior, LocalDate finAnterior) {

    public static TramoMes hasta(LocalDate hoy) {
        LocalDate inicio = hoy.withDayOfMonth(1);
        // minusMonths ya recorta al último día del mes anterior cuando ese día no existe allí.
        return new TramoMes(inicio, hoy, inicio.minusMonths(1), hoy.minusMonths(1));
    }

    /** Primer instante del tramo actual, en la hora con que el servidor guarda las fechas. */
    public LocalDateTime desdeEnServidor() {
        return enServidor(inicio);
    }

    /** Primer instante después del tramo actual (límite excluido). */
    public LocalDateTime hastaEnServidor() {
        return enServidor(fin.plusDays(1));
    }

    public LocalDateTime desdeAnteriorEnServidor() {
        return enServidor(inicioAnterior);
    }

    public LocalDateTime hastaAnteriorEnServidor() {
        return enServidor(finAnterior.plusDays(1));
    }

    /**
     * Medianoche del gimnasio convertida a la zona del servidor. En Render (UTC) el 1 de
     * diciembre a las 00:00 de Managua es el 1 de diciembre a las 06:00: un pago del 30 de
     * noviembre a las 19:00 de Managua, guardado como 1 de diciembre 01:00, queda en noviembre.
     */
    private static LocalDateTime enServidor(LocalDate dia) {
        return dia.atStartOfDay(FechaNegocio.zona())
                .withZoneSameInstant(ZoneId.systemDefault())
                .toLocalDateTime();
    }
}
