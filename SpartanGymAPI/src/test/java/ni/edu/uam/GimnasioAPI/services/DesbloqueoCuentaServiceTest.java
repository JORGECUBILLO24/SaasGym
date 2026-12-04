package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.LimitadorIntentos;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** HU-74 CA3: el administrador levanta la espera por intentos fallidos. */
class DesbloqueoCuentaServiceTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final LimitadorIntentos limitador = mock(LimitadorIntentos.class);
    private final DesbloqueoCuentaService servicio = new DesbloqueoCuentaService(usuarios, limitador);
    private final UsernamePasswordAuthenticationToken admin = new UsernamePasswordAuthenticationToken("admin@ejemplo.com", null);

    @Test
    void borraLosContadoresDeLoginCambioYRecuperacion() {
        actor("admin@ejemplo.com", "ROLE_ADMIN");
        Usuario socio = usuario("Socio@Ejemplo.com ", "ROLE_SOCIO");

        servicio.desbloquear(socio.getId(), admin);

        verify(limitador).reiniciar("login:socio@ejemplo.com");
        verify(limitador).reiniciar("cambiar-password:socio@ejemplo.com");
        verify(limitador).reiniciar("recuperar:socio@ejemplo.com");
    }

    @Test
    void unAdminNoDesbloqueaAlSuperadmin() {
        actor("admin@ejemplo.com", "ROLE_ADMIN");
        Usuario superadmin = usuario("super@ejemplo.com", "ROLE_SUPERADMIN");

        assertThatThrownBy(() -> servicio.desbloquear(superadmin.getId(), admin)).isInstanceOf(AccesoDenegadoException.class);
        verify(limitador, never()).reiniciar(any());
    }

    @Test
    void usuarioDeOtroGimnasioNoExiste() {
        actor("admin@ejemplo.com", "ROLE_ADMIN");
        UUID ajeno = UUID.randomUUID();
        when(usuarios.findById(ajeno)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.desbloquear(ajeno, admin)).isInstanceOf(RecursoNoEncontradoException.class);
        verify(limitador, never()).reiniciar(any());
    }

    private void actor(String email, String rol) {
        Usuario actor = nuevo(email, rol);
        when(usuarios.findByEmailIgnoreCase(email)).thenReturn(Optional.of(actor));
    }

    private Usuario usuario(String email, String rol) {
        Usuario usuario = nuevo(email, rol);
        when(usuarios.findById(usuario.getId())).thenReturn(Optional.of(usuario));
        return usuario;
    }

    private static Usuario nuevo(String email, String rolNombre) {
        Rol rol = new Rol();
        rol.setNombre(rolNombre);
        Usuario usuario = new Usuario();
        usuario.setId(UUID.randomUUID());
        usuario.setEmail(email);
        usuario.setRol(rol);
        return usuario;
    }
}
