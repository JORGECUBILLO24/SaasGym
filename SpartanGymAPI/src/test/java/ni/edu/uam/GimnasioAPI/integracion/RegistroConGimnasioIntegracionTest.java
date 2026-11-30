package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.dto.AuthResponse;
import ni.edu.uam.GimnasioAPI.dto.RegisterPersonalRequest;
import ni.edu.uam.GimnasioAPI.dto.RegisterRequest;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.services.AuthService;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.services.PersonalService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

/**
 * Con @TenantId, Hibernate asigna el gimnasio recién al hacer el INSERT (flush). Las altas que
 * usaban el usuario en memoria justo después de guardarlo (JWT, correo) lo veían sin gimnasio
 * y fallaban con 500. Estas pruebas registran contra un PostgreSQL real con el gimnasio activo.
 * Datos de prueba desechables: la transacción de cada prueba se revierte al terminar.
 */
@Transactional
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class RegistroConGimnasioIntegracionTest extends IntegracionPostgresBase {

    @Autowired private PersonalService personalService;
    @Autowired private AuthService authService;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private JwtService jwtService;
    @MockitoBean private NotificacionService notificacionService;

    @Test
    void registrarPersonalLoAsignaAlGimnasioActivoYNoDevuelveSuToken() {
        RegisterPersonalRequest request = new RegisterPersonalRequest();
        request.setEmail("entrenador.prueba." + UUID.randomUUID() + "@ejemplo.com");
        request.setPassword("ClaveDePrueba123!");
        request.setNombres("Entrenador");
        request.setApellidos("De Prueba");
        request.setRol("ROLE_ENTRENADOR");

        AuthResponse respuesta = personalService.registrarPersonal(request);

        Usuario creado = usuarioRepository.findById(UUID.fromString(respuesta.getId())).orElseThrow();
        assertThat(creado.getGimnasioId()).isEqualTo(gimnasioPruebasId);
        // El administrador no debe recibir una sesión válida del empleado que acaba de crear.
        assertThat(respuesta.getToken()).isNull();
        assertThat(respuesta.getRol()).isEqualTo("ROLE_ENTRENADOR");
    }

    @Test
    void registrarSocioLoAsignaAlGimnasioActivoConTokenYCorreoDeEseGimnasio() {
        RegisterRequest request = new RegisterRequest();
        request.setEmail("socio.prueba." + UUID.randomUUID() + "@ejemplo.com");
        request.setPassword("ClaveDePrueba123!");
        request.setNombres("Socio");
        request.setApellidos("De Prueba");

        AuthResponse respuesta = authService.register(request);

        Usuario creado = usuarioRepository.findById(UUID.fromString(respuesta.getId())).orElseThrow();
        assertThat(creado.getGimnasioId()).isEqualTo(gimnasioPruebasId);
        assertThat(jwtService.extractGimnasioId(respuesta.getToken())).isEqualTo(gimnasioPruebasId);
        verify(notificacionService).enviarCorreoBienvenida(eq(gimnasioPruebasId), eq(creado.getEmail()), anyString());
    }
}
