package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.dto.ActualizarSocioRequest;
import ni.edu.uam.GimnasioAPI.dto.AuthResponse;
import ni.edu.uam.GimnasioAPI.dto.RegisterRequest;
import ni.edu.uam.GimnasioAPI.dto.SocioCambioResponse;
import ni.edu.uam.GimnasioAPI.dto.SocioResponse;
import ni.edu.uam.GimnasioAPI.exceptions.CedulaDuplicadaException;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.services.AuthService;
import ni.edu.uam.GimnasioAPI.services.EdicionSocioService;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * HU-08 contra PostgreSQL real: la edición se guarda, el historial queda en el gimnasio activo
 * y los índices únicos de correo y cédula se respetan. Sin @Transactional de clase (abriría la
 * sesión de Hibernate antes de fijar el gimnasio). Correos y cédulas aleatorios.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class EdicionSocioIntegracionTest extends IntegracionPostgresBase {

    @Autowired private AuthService authService;
    @Autowired private EdicionSocioService edicionSocioService;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockitoBean private NotificacionService notificacionService;

    private final UsernamePasswordAuthenticationToken recepcion =
            new UsernamePasswordAuthenticationToken("recepcion.prueba@ejemplo.com", "", List.of());

    private static String correo() {
        return "socio.edicion." + UUID.randomUUID() + "@ejemplo.com";
    }

    private static String cedula() {
        return String.format("%013d", Math.abs(UUID.randomUUID().getMostSignificantBits() % 10_000_000_000_000L)) + "E";
    }

    private UUID registrarSocio(String email, String cedula) {
        RegisterRequest request = new RegisterRequest();
        request.setEmail(email);
        request.setPassword("ClaveDePrueba123!");
        request.setNombres("Socio");
        request.setApellidos("Edición");
        request.setCedula(cedula);
        AuthResponse creado = authService.register(request);
        return UUID.fromString(creado.getId());
    }

    @Test
    void editaLosDatosYGuardaElHistorialEnElGimnasioActivo() {
        String cedula = cedula();
        UUID socioId = registrarSocio(correo(), cedula);
        String nuevoCorreo = correo();
        int versionAntes = usuarioRepository.findById(socioId).orElseThrow().getAuthVersion();

        SocioResponse editado = edicionSocioService.actualizar(socioId, new ActualizarSocioRequest(
                "Socio", "Edición", nuevoCorreo, "+505 8888 2222", "Barrio de prueba, casa 1", cedula), recepcion);

        assertThat(editado.getEmail()).isEqualTo(nuevoCorreo);
        assertThat(editado.getTelefono()).isEqualTo("+505 8888 2222");
        assertThat(editado.getDireccion()).isEqualTo("Barrio de prueba, casa 1");
        Usuario cuenta = usuarioRepository.findById(socioId).orElseThrow();
        assertThat(cuenta.getAuthVersion()).isGreaterThan(versionAntes);

        List<SocioCambioResponse> historial = edicionSocioService.historial(socioId);
        assertThat(historial).hasSize(1);
        assertThat(historial.get(0).actorEmail()).isEqualTo("recepcion.prueba@ejemplo.com");
        assertThat(historial.get(0).campos()).containsExactly("correo", "teléfono", "dirección");
        assertThat(historial.get(0).fecha()).isNotNull();
        UUID gimnasioDelCambio = jdbcTemplate.queryForObject(
                "SELECT gimnasio_id FROM socio_cambios WHERE socio_id = ?", UUID.class, socioId);
        assertThat(gimnasioDelCambio).isEqualTo(gimnasioPruebasId);
    }

    @Test
    void elCorreoYLaCedulaSiguenSiendoUnicos() {
        String correoOcupado = correo();
        String cedulaOcupada = cedula();
        registrarSocio(correoOcupado, cedulaOcupada);
        String propioCorreo = correo();
        UUID socioId = registrarSocio(propioCorreo, cedula());

        assertThatThrownBy(() -> edicionSocioService.actualizar(socioId, new ActualizarSocioRequest(
                "Socio", "Edición", correoOcupado.toUpperCase(), null, null, null), recepcion))
                .isInstanceOf(ConflictoException.class);
        assertThatThrownBy(() -> edicionSocioService.actualizar(socioId, new ActualizarSocioRequest(
                "Socio", "Edición", propioCorreo, null, null, cedulaOcupada), recepcion))
                .isInstanceOf(CedulaDuplicadaException.class);

        assertThat(usuarioRepository.findById(socioId).orElseThrow().getEmail()).isEqualTo(propioCorreo);
        assertThat(edicionSocioService.historial(socioId)).isEmpty();
    }
}
