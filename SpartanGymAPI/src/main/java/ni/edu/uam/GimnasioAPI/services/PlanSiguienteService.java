package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PlanSiguienteResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.TipoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PlanSiguienteService {

    private final UsuarioRepository usuarioRepository;
    private final SocioRepository socioRepository;
    private final TipoMembresiaRepository tipoMembresiaRepository;

    @Transactional
    public PlanSiguienteResponse elegir(String email, Integer tipoMembresiaId) {
        if (tipoMembresiaId == null) {
            throw new ReglaNegocioException("Selecciona un plan de membresía.");
        }

        Socio socio = socioAutenticado(email);
        TipoMembresia tipo = tipoMembresiaRepository.findById(tipoMembresiaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Tipo de membresía no encontrado"));
        if (!Objects.equals(socio.getGimnasioId(), tipo.getGimnasioId())) {
            throw new RecursoNoEncontradoException("Tipo de membresía no encontrado");
        }
        socio.setTipoMembresiaSiguiente(tipo);
        socioRepository.save(socio);
        return desde(tipo);
    }

    @Transactional
    public PlanSiguienteResponse cancelar(String email) {
        Socio socio = socioAutenticado(email);
        socio.setTipoMembresiaSiguiente(null);
        socioRepository.save(socio);
        return new PlanSiguienteResponse(null, null);
    }

    private Socio socioAutenticado(String email) {
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
        return socioRepository.findById(usuario.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
    }

    private PlanSiguienteResponse desde(TipoMembresia tipo) {
        return new PlanSiguienteResponse(tipo.getId(), tipo.getNombre());
    }
}
