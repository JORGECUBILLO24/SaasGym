package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.ActualizarPerfilRequest;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * El personal podía cambiar su propio correo a uno que ya usaba otra cuenta y seguía con las
 * sesiones abiertas a nombre del correo viejo. Ahora: correo único en la plataforma y, si cambia,
 * se cierran las sesiones (igual que en la edición de socios, HU-08).
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PersonalServicePerfilCorreoTest {

    private static final String CORREO = "recepcion@ejemplo.com";

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PersonalRepository personalRepository;
    @Mock private TenantLookupService tenantLookupService;
    @Mock private LimitesPlanService limitesPlan;

    @InjectMocks private PersonalService servicio;

    private Usuario usuario;
    private final Authentication auth = new UsernamePasswordAuthenticationToken(CORREO, null, List.of());

    @BeforeEach
    void preparar() {
        Rol rol = new Rol();
        rol.setNombre("ROLE_RECEPCIONISTA");
        usuario = new Usuario();
        usuario.setId(UUID.randomUUID());
        usuario.setEmail(CORREO);
        usuario.setRol(rol);
        usuario.setActivo(true);
        Personal personal = new Personal();
        personal.setUsuario(usuario);
        personal.setNombres("Rita");
        when(usuarioRepository.findByEmail(CORREO)).thenReturn(Optional.of(usuario));
        when(personalRepository.findById(usuario.getId())).thenReturn(Optional.of(personal));
        when(personalRepository.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private ActualizarPerfilRequest conCorreo(String correo) {
        ActualizarPerfilRequest request = new ActualizarPerfilRequest();
        request.setEmail(correo);
        return request;
    }

    @Test
    void correoQueYaUsaOtraCuenta_esConflictoYNoSeGuarda() {
        when(tenantLookupService.correoUsuarioEnUso("otra@ejemplo.com")).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizarPerfilActual(auth, conCorreo("Otra@Ejemplo.com ")))
                .isInstanceOf(ConflictoException.class);
        assertThat(usuario.getEmail()).isEqualTo(CORREO);
        verify(usuarioRepository, never()).save(any());
    }

    @Test
    void cambiarElCorreo_cierraLasSesionesAbiertas() {
        int versionAntes = usuario.getAuthVersion();
        when(tenantLookupService.correoUsuarioEnUso("nueva@ejemplo.com")).thenReturn(false);

        servicio.actualizarPerfilActual(auth, conCorreo("nueva@ejemplo.com"));

        assertThat(usuario.getEmail()).isEqualTo("nueva@ejemplo.com");
        assertThat(usuario.getAuthVersion()).isEqualTo(versionAntes + 1);
    }

    @Test
    void elMismoCorreoConOtrasMayusculas_noCuentaComoCambio() {
        int versionAntes = usuario.getAuthVersion();

        servicio.actualizarPerfilActual(auth, conCorreo("Recepcion@Ejemplo.com"));

        assertThat(usuario.getEmail()).isEqualTo(CORREO);
        assertThat(usuario.getAuthVersion()).isEqualTo(versionAntes);
        verify(tenantLookupService, never()).correoUsuarioEnUso(anyString());
    }
}
