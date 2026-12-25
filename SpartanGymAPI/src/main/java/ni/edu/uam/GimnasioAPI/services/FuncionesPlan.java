package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.PlanSinFuncionException;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.function.Predicate;

/**
 * Funciones de la app que abre el plan del socio. Manda la membresía vigente hoy: vencida o sin
 * membresía, quedan cerradas. Lo que el socio ya guardó lo puede seguir viendo.
 */
@Component
@RequiredArgsConstructor
public class FuncionesPlan {

    private final MembresiaSocioRepository membresiaRepository;

    public boolean comidas(UUID socioId) {
        return incluye(socioId, TipoMembresia::isIncluyeComidas);
    }

    public boolean fotoFisico(UUID socioId) {
        return incluye(socioId, TipoMembresia::isIncluyeFotoFisico);
    }

    public void exigirComidas(UUID socioId) {
        if (!comidas(socioId)) {
            throw new PlanSinFuncionException("Tu membresía no incluye Comidas. Pregunta en recepción por un plan que la tenga.");
        }
    }

    public void exigirFotoFisico(UUID socioId) {
        if (!fotoFisico(socioId)) {
            throw new PlanSinFuncionException("Tu membresía no incluye el análisis con foto. Puedes guardar tu objetivo solo con tus medidas.");
        }
    }

    private boolean incluye(UUID socioId, Predicate<TipoMembresia> funcion) {
        return membresiaRepository.findFirstBySocioUsuarioIdAndEstado(socioId, "Activa")
                .filter(m -> m.getFechaVencimiento() == null || !m.getFechaVencimiento().isBefore(FechaNegocio.hoy()))
                .map(m -> funcion.test(m.getTipoMembresia()))
                .orElse(false);
    }
}
