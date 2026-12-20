package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Horario de una sucursal tal como lo eligen los selectores de la web: horas «06:00 AM» y días
 * de la semana LU..DO. Se valida aquí para que nadie guarde un horario escrito a mano y mal formado.
 */
public final class HorarioSucursal {

    /** Orden de la semana; también es el orden en que se guardan los días. */
    public static final List<String> DIAS = List.of("LU", "MA", "MI", "JU", "VI", "SA", "DO");
    public static final String TODOS_LOS_DIAS = String.join(",", DIAS);

    private static final Pattern HORA = Pattern.compile("^(0[1-9]|1[0-2]):[0-5]\\d (AM|PM)$");

    private HorarioSucursal() {
    }

    private static final Pattern HORA_24 = Pattern.compile("^([01]?\\d|2[0-3]):([0-5]\\d)$");

    /**
     * «6:00 am» → «06:00 AM». También acepta 24 horas («22:00» → «10:00 PM») de clientes que ya
     * lo mandaban así. Rechaza cualquier otra cosa.
     */
    public static String hora(String valor, String campo) {
        String limpio = valor == null ? "" : valor.strip().toUpperCase(Locale.ROOT);
        var h24 = HORA_24.matcher(limpio);
        if (h24.matches()) {
            int h = Integer.parseInt(h24.group(1));
            limpio = String.format(Locale.ROOT, "%02d:%s %s", h % 12 == 0 ? 12 : h % 12, h24.group(2), h < 12 ? "AM" : "PM");
        }
        if (limpio.matches("^\\d:\\d{2} (AM|PM)$")) limpio = "0" + limpio;
        if (!HORA.matcher(limpio).matches()) {
            throw new ReglaNegocioException("Elige la " + campo + " con el selector (por ejemplo, 06:00 AM).");
        }
        return limpio;
    }

    /** Apertura y cierre válidas y distintas. */
    public static String[] horario(String apertura, String cierre) {
        String a = hora(apertura, "hora de apertura");
        String c = hora(cierre, "hora de cierre");
        if (a.equals(c)) throw new ReglaNegocioException("La hora de apertura y la de cierre no pueden ser la misma.");
        return new String[]{a, c};
    }

    /**
     * Días que abre, en el orden de la semana y sin repetir: ["SA", "lu"] → «LU,SA». Sin días
     * (null) se entiende toda la semana, como antes de existir el campo; una lista vacía es error.
     */
    public static String dias(Collection<String> dias) {
        if (dias == null) return TODOS_LOS_DIAS;
        List<String> elegidos = dias.stream()
                .map(d -> d == null ? "" : d.strip().toUpperCase(Locale.ROOT))
                .toList();
        for (String d : elegidos) {
            if (!DIAS.contains(d)) throw new ReglaNegocioException("Día de atención no válido: " + d);
        }
        if (elegidos.isEmpty()) throw new ReglaNegocioException("Elige al menos un día en que abre la sucursal.");
        return String.join(",", DIAS.stream().filter(elegidos::contains).toList());
    }
}
