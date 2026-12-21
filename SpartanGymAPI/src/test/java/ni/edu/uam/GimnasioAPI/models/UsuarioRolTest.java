package ni.edu.uam.GimnasioAPI.models;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Con qué rol trabaja una cuenta: el de superadmin solo vale dentro de la plataforma. */
class UsuarioRolTest {

    @Test
    void superadminEnLaPlataformaTrabajaComoSuperadmin() {
        assertThat(cuenta("ROLE_SUPERADMIN", Gimnasio.PLATAFORMA_ID).nombreRol()).isEqualTo("ROLE_SUPERADMIN");
    }

    @Test
    void superadminEnUnGimnasioTrabajaComoAdministradorYConservaSuRolReal() {
        Usuario cuenta = cuenta("ROLE_SUPERADMIN", UUID.randomUUID());

        assertThat(cuenta.nombreRol()).isEqualTo("ROLE_ADMIN");
        assertThat(cuenta.getRol().getNombre()).isEqualTo("ROLE_SUPERADMIN");
    }

    @Test
    void losDemasRolesNoCambian() {
        for (String rol : List.of("ROLE_ADMIN", "ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR", "ROLE_SOCIO")) {
            assertThat(cuenta(rol, UUID.randomUUID()).nombreRol()).isEqualTo(rol);
        }
    }

    @Test
    void sinRolNoHayNingunPermiso() {
        assertThat(new Usuario().nombreRol()).isEmpty();
    }

    private static Usuario cuenta(String nombreRol, UUID gimnasioId) {
        Rol rol = new Rol();
        rol.setNombre(nombreRol);
        Usuario usuario = new Usuario();
        usuario.setGimnasioId(gimnasioId);
        usuario.setRol(rol);
        return usuario;
    }
}
