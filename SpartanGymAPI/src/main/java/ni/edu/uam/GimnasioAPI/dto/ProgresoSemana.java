package ni.edu.uam.GimnasioAPI.dto;

import java.util.Set;
import java.util.UUID;

public record ProgresoSemana(int planificados, int completados, double progreso, Set<UUID> renglonesCompletados) {
}
