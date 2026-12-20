package ni.edu.uam.GimnasioAPI.ia;

import ni.edu.uam.GimnasioAPI.exceptions.LimiteDiarioIaException;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Análisis con IA por socio y por día, para cuidar la cuota del proveedor. Cuenta cada foto
 * analizada aunque el socio no termine de registrar la comida (la IA ya trabajó).
 *
 * En memoria: con una sola instancia (el despliegue actual) es exacto; con varias, cada una
 * lleva su propia cuenta y el límite real puede multiplicarse.
 */
@Component
public class CupoDiarioIa {

    public enum Tipo { COMIDA, OBJETIVO }

    private record Clave(UUID socioId, Tipo tipo, LocalDate dia) {
    }

    private final Map<Clave, Integer> usados = new ConcurrentHashMap<>();

    public int restantes(UUID socioId, Tipo tipo, int limite) {
        return Math.max(0, limite - usados.getOrDefault(new Clave(socioId, tipo, FechaNegocio.hoy()), 0));
    }

    /** Reserva un análisis o lanza 429 si ya no quedan. */
    public void consumir(UUID socioId, Tipo tipo, int limite) {
        LocalDate hoy = FechaNegocio.hoy();
        usados.keySet().removeIf(c -> c.dia().isBefore(hoy));
        int[] resultado = new int[1];
        usados.compute(new Clave(socioId, tipo, hoy), (k, v) -> {
            int actual = v == null ? 0 : v;
            resultado[0] = actual;
            return actual >= limite ? actual : actual + 1;
        });
        if (resultado[0] >= limite) {
            throw new LimiteDiarioIaException(limite);
        }
    }

    /** Devuelve el análisis si la IA falló: no fue culpa del socio. */
    public void devolver(UUID socioId, Tipo tipo) {
        usados.computeIfPresent(new Clave(socioId, tipo, FechaNegocio.hoy()), (k, v) -> v <= 1 ? null : v - 1);
    }
}
