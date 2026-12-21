package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SerieRequest;
import ni.edu.uam.GimnasioAPI.util.RelojCelular;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Optional;

/** Qué valores se aceptan en una serie. Los límites son los mismos que revisa la base (V25). */
final class ReglasSerie {

    private static final int MAXIMO_NUMERO = 50;
    private static final int MAXIMO_REPETICIONES = 500;
    private static final BigDecimal MAXIMO_KG = new BigDecimal("1000");
    private static final BigDecimal CASI_CERO = new BigDecimal("0.001");

    private ReglasSerie() {
    }

    /** El motivo por el que no se puede guardar, escrito para el socio; vacío si está bien. */
    static Optional<String> problema(SerieRequest serie) {
        if (!entre(serie.numero(), 1, MAXIMO_NUMERO)) {
            return Optional.of("El número de serie va de 1 a 50.");
        }
        if (!pesoValido(serie.pesoKg())) {
            return Optional.of("El peso va de 0 a 1000 kg.");
        }
        if (!entre(serie.repeticiones(), 1, MAXIMO_REPETICIONES)) {
            return Optional.of("Las repeticiones van de 1 a 500.");
        }
        if (!entre(serie.revision(), 1, Integer.MAX_VALUE)) {
            return Optional.of("La revisión empieza en 1.");
        }
        if (!RelojCelular.esValido(serie.realizadaEn())) {
            return Optional.of("La serie no trae una hora válida.");
        }
        return Optional.empty();
    }

    /** Kilos con 2 decimales, de mitad hacia arriba. */
    static BigDecimal redondear(BigDecimal kilos) {
        return kilos.setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean pesoValido(BigDecimal kilos) {
        // Primero se compara y después se redondea: redondear un 1e999999999 agotaría la memoria.
        if (kilos == null || kilos.signum() < 0 || kilos.compareTo(MAXIMO_KG.add(BigDecimal.ONE)) > 0) {
            return false;
        }
        if (kilos.signum() > 0 && kilos.compareTo(CASI_CERO) < 0) {
            return false;
        }
        return redondear(kilos).compareTo(MAXIMO_KG) <= 0;
    }

    private static boolean entre(Integer valor, int minimo, int maximo) {
        return valor != null && valor >= minimo && valor <= maximo;
    }
}
