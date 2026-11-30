package ni.edu.uam.GimnasioAPI.security;

import ni.edu.uam.GimnasioAPI.exceptions.CambioPasswordRequeridoException;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** HU-05: con contraseña temporal la API solo deja cambiarla, cerrar sesión y leer la marca. */
class ClaveTemporalInterceptorTest {

    private final ClaveTemporalInterceptor interceptor = new ClaveTemporalInterceptor();

    private void sesionCon(boolean claveTemporal) {
        Rol rol = new Rol();
        rol.setNombre("ROLE_RECEPCIONISTA");
        Usuario usuario = new Usuario();
        usuario.setEmail("recepcion@ejemplo.com");
        usuario.setRol(rol);
        usuario.setDebeCambiarPassword(claveTemporal);
        UserDetailsImpl detalles = new UserDetailsImpl(usuario);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(detalles, null, detalles.getAuthorities()));
    }

    private boolean pedir(String metodo, String ruta) {
        return interceptor.preHandle(new MockHttpServletRequest(metodo, ruta), new MockHttpServletResponse(), new Object());
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void conClaveTemporalSoloPuedeCambiarlaOCerrarSesion() {
        sesionCon(true);

        assertThatThrownBy(() -> pedir("GET", "/api/socios")).isInstanceOf(CambioPasswordRequeridoException.class);
        assertThatThrownBy(() -> pedir("POST", "/api/personal/registrar")).isInstanceOf(CambioPasswordRequeridoException.class);
        assertThat(pedir("POST", "/api/auth/cambiar-password")).isTrue();
        assertThat(pedir("POST", "/api/auth/logout")).isTrue();
        assertThat(pedir("GET", "/api/configuracion")).isTrue();
    }

    @Test
    void conClaveDefinitivaNoBloqueaNada() {
        sesionCon(false);

        assertThat(pedir("GET", "/api/socios")).isTrue();
    }
}
