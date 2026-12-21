package ni.edu.uam.GimnasioAPI.util;

import java.time.Duration;
import java.time.Instant;

/**
 * Pasa los instantes del celular a la hora del servidor. Si el reloj del celular está mal puesto,
 * se nota en la hora de envío: se corre todo esa diferencia. Una diferencia corta no se corrige,
 * porque puede ser solo lo que tardó la API en despertar (hasta unos 4 minutos).
 */
public final class RelojCelular {

    static final Duration MARGEN = Duration.ofMinutes(15);

    /** Fuera de estos límites no es una fecha de entrenamiento y la base no podría guardarla. */
    private static final Instant MINIMO = Instant.EPOCH;
    private static final Instant MAXIMO = Instant.parse("2200-01-01T00:00:00Z");

    private final Instant ahora;
    private final Duration correccion;

    private RelojCelular(Instant ahora, Duration correccion) {
        this.ahora = ahora;
        this.correccion = correccion;
    }

    /** @param enviadoEn hora del celular al enviar; tiene que ser {@link #esValido válida} */
    public static RelojCelular de(Instant enviadoEn, Instant ahora) {
        Duration diferencia = Duration.between(enviadoEn, ahora);
        return new RelojCelular(ahora, diferencia.abs().compareTo(MARGEN) > 0 ? diferencia : Duration.ZERO);
    }

    public static boolean esValido(Instant instante) {
        return instante != null && !instante.isBefore(MINIMO) && instante.isBefore(MAXIMO);
    }

    /** El instante según el servidor. Nunca queda en el futuro. */
    public Instant corregir(Instant delCelular) {
        Instant corregido = delCelular.plus(correccion);
        return corregido.isAfter(ahora) ? ahora : corregido;
    }
}
