package ni.edu.uam.GimnasioAPI.util;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.OffsetDateTime;

/**
 * "Hoy" según el reloj del gimnasio, no el del servidor.
 *
 * La API corre en Render con el reloj en UTC, pero el gimnasio vive en America/Managua (UTC-6).
 * Con LocalDate.now() del servidor, a partir de las 18:00 hora local ya era "mañana": una
 * membresía que vence hoy se trataba como vencida seis horas antes de tiempo (la entrada la
 * marcaba "Sin membresía" y el proceso nocturno la cerraba esa misma tarde).
 *
 * Las fechas de vencimiento son fechas de calendario del gimnasio, así que se comparan siempre
 * contra este "hoy". La zona se cambia con la variable APP_ZONA_HORARIA.
 */
public final class FechaNegocio {

    public static final String ZONA_POR_DEFECTO = "America/Managua";

    private static volatile Clock reloj = Clock.system(zonaConfigurada());

    private FechaNegocio() {
    }

    public static LocalDate hoy() {
        return LocalDate.now(reloj);
    }

    /** La fecha y la hora de pared ahora mismo en el gimnasio (para textos, no para guardar). */
    public static LocalDateTime ahora() {
        return LocalDateTime.now(reloj);
    }

    /** El instante actual con el mismo reloj, para comparar con las horas que mandan los celulares. */
    public static Instant instante() {
        return reloj.instant();
    }

    public static ZoneId zona() {
        return reloj.getZone();
    }

    /**
     * Zona en la que el servidor guarda las horas (LocalDateTime.now() sin zona). En Render es UTC.
     * Sirve para convertirlas a la zona del gimnasio; el nombre es el que entiende PostgreSQL.
     */
    public static String zonaDelServidor() {
        String id = ZoneId.systemDefault().getId();
        return "Z".equals(id) ? "UTC" : id;
    }

    /**
     * Una hora guardada por el servidor, dicha en la hora del gimnasio y con su desfase
     * («2026-12-20T20:15:00-06:00»). Es como van en las respuestas: el navegador la entiende y la app,
     * que lee los dígitos sin mirar la zona, también muestra la correcta.
     */
    public static OffsetDateTime enElGimnasio(LocalDateTime delServidor) {
        return delServidor == null ? null
                : delServidor.atZone(ZoneId.systemDefault()).withZoneSameInstant(zona()).toOffsetDateTime();
    }

    /**
     * Medianoche del gimnasio convertida a la zona del servidor. En Render (UTC) el 1 de
     * diciembre a las 00:00 de Managua es el 1 de diciembre a las 06:00: un pago del 30 de
     * noviembre a las 19:00 de Managua, guardado como 1 de diciembre 01:00, queda en noviembre.
     */
    public static LocalDateTime inicioEnServidor(LocalDate dia) {
        return dia.atStartOfDay(zona()).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    /** Solo para pruebas: fija el reloj. */
    public static void usarReloj(Clock nuevo) {
        reloj = nuevo;
    }

    /** Solo para pruebas: vuelve al reloj del sistema en la zona configurada. */
    public static void restablecer() {
        reloj = Clock.system(zonaConfigurada());
    }

    static ZoneId zonaConfigurada() {
        String valor = System.getenv("APP_ZONA_HORARIA");
        if (valor == null || valor.isBlank()) {
            return ZoneId.of(ZONA_POR_DEFECTO);
        }
        try {
            return ZoneId.of(valor.trim());
        } catch (DateTimeException e) {
            throw new IllegalStateException("APP_ZONA_HORARIA no es una zona válida: " + valor, e);
        }
    }
}
