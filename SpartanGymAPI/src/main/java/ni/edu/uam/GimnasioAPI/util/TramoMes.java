package ni.edu.uam.GimnasioAPI.util;

import java.time.LocalDate;
import java.time.LocalDateTime;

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
        return FechaNegocio.inicioEnServidor(inicio);
    }

    /** Primer instante después del tramo actual (límite excluido). */
    public LocalDateTime hastaEnServidor() {
        return FechaNegocio.inicioEnServidor(fin.plusDays(1));
    }

    public LocalDateTime desdeAnteriorEnServidor() {
        return FechaNegocio.inicioEnServidor(inicioAnterior);
    }

    public LocalDateTime hastaAnteriorEnServidor() {
        return FechaNegocio.inicioEnServidor(finAnterior.plusDays(1));
    }
}
