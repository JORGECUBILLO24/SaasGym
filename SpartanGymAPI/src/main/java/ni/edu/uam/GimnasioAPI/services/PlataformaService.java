package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.dto.GimnasioPlataformaResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PlataformaRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Lo que hace quien administra la plataforma. En el log va su id y no su correo: esa cuenta es la
 * llave de todos los gimnasios y su correo no se escribe en ningún lado.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlataformaService {

    private final PlataformaRepository plataformaRepository;
    private final GimnasioRepository gimnasioRepository;

    @Transactional(readOnly = true)
    public List<GimnasioPlataformaResponse> listarGimnasios() {
        return plataformaRepository.listar(FechaNegocio.hoy());
    }

    /**
     * Suspendido, nadie entra y las sesiones abiertas dejan de servir. Al reactivarlo no reviven:
     * cada quien vuelve a iniciar sesión.
     */
    @Transactional
    public boolean cambiarEstado(UUID gimnasioId, boolean activo, Usuario autor) {
        Gimnasio gimnasio = gimnasioRepository.bloquearPorId(gimnasioId)
                .filter(encontrado -> !Boolean.TRUE.equals(encontrado.getEsPlataforma()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Gimnasio no encontrado"));
        if (gimnasio.getActivo() == activo) {
            return activo;
        }
        if (!activo && gimnasioId.equals(autor.getGimnasioId())) {
            throw new ConflictoException("No puedes suspender el gimnasio con el que iniciaste sesión.");
        }
        gimnasio.setActivo(activo);
        gimnasioRepository.save(gimnasio);
        if (!activo) {
            plataformaRepository.cerrarSesiones(gimnasioId);
        }
        log.info("Gimnasio {} {} por la cuenta de plataforma {}", gimnasio.getSlug(),
                activo ? "reactivado" : "suspendido", autor.getId());
        return activo;
    }
}
