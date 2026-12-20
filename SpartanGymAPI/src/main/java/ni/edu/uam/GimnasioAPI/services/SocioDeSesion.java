package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.NoAutenticadoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

/** El socio sale siempre de la sesión, nunca de un id en la ruta: cada uno ve solo lo suyo. */
@Component
@RequiredArgsConstructor
public class SocioDeSesion {

    private final UsuarioRepository usuarioRepository;
    private final SocioRepository socioRepository;

    public Socio obtener(Authentication auth) {
        if (auth == null || auth.getName() == null) {
            throw new NoAutenticadoException("Inicia sesión de nuevo.");
        }
        Usuario usuario = usuarioRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new NoAutenticadoException("Inicia sesión de nuevo."));
        return socioRepository.findById(usuario.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Este apartado es solo para socios."));
    }
}
