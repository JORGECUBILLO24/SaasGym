package ni.edu.uam.GimnasioAPI.util;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * A qué renglón de la rutina corresponde cada día de la semana en que se hizo un ejercicio. Cada
 * renglón se cumple una sola vez: primero el programado para ese día; lo hecho en otro día cubre el
 * primero que siga pendiente, de lunes a domingo.
 */
public final class RepartoSemanal {

    private RepartoSemanal() {
    }

    /**
     * @param renglones los del mismo ejercicio en una rutina
     * @param diaSemana 1 = lunes ... 7 = domingo; nulo si el renglón no tiene día
     * @param fechas    los días de una misma semana en que se hizo
     * @return por cada fecha que cubre un renglón, cuál; las que sobran no salen
     */
    public static <T> Map<LocalDate, T> repartir(List<T> renglones, Function<T, Integer> diaSemana,
                                                 Collection<LocalDate> fechas) {
        List<T> pendientes = new ArrayList<>(renglones);
        pendientes.sort(Comparator.comparing(diaSemana, Comparator.nullsLast(Comparator.naturalOrder())));
        List<LocalDate> enOrden = fechas.stream().distinct().sorted().toList();
        Map<LocalDate, T> reparto = new LinkedHashMap<>();
        for (LocalDate fecha : enOrden) {
            for (int i = 0; i < pendientes.size(); i++) {
                if (Integer.valueOf(fecha.getDayOfWeek().getValue()).equals(diaSemana.apply(pendientes.get(i)))) {
                    reparto.put(fecha, pendientes.remove(i));
                    break;
                }
            }
        }
        for (LocalDate fecha : enOrden) {
            if (!reparto.containsKey(fecha) && !pendientes.isEmpty()) {
                reparto.put(fecha, pendientes.remove(0));
            }
        }
        return reparto;
    }
}
