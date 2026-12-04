package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.LimitadorIntentos;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * HU-74 CA3: tras varios intentos fallidos la cuenta queda en espera unos minutos; el
 * administrador puede levantar esa espera antes de tiempo, por ejemplo cuando el socio está en
 * recepción y confirma quién es. No cambia la contraseña ni abre sesión por nadie.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DesbloqueoCuentaService {

    // Las mismas claves que cuenta AuthController para esa cuenta.
    static final List<String> PREFIJOS = List.of("login:", "cambiar-password:", "recuperar:");

    private final UsuarioRepository usuarioRepository;
    private final LimitadorIntentos limitador;

    @Transactional
    public void desbloquear(UUID usuarioId, Authentication auth) {
        Usuario actor = usuarioRepository.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new AccesoDenegadoException("Sesión no válida"));
        // El repositorio filtra por gimnasio: el usuario de otro gimnasio no existe aquí (404).
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
        boolean objetivoEsSuperadmin = usuario.getRol() != null && "ROLE_SUPERADMIN".equals(usuario.getRol().getNombre());
        boolean actorEsSuperadmin = actor.getRol() != null && "ROLE_SUPERADMIN".equals(actor.getRol().getNombre());
        if (objetivoEsSuperadmin && !actorEsSuperadmin) {
            throw new AccesoDenegadoException("No puedes desbloquear la cuenta del superadministrador");
        }

        String correo = LimitadorIntentos.normalizarEmail(usuario.getEmail());
        PREFIJOS.forEach(prefijo -> limitador.reiniciar(prefijo + correo));
        log.info("{} desbloqueó la cuenta {}", actor.getEmail(), usuario.getEmail());
    }
}
