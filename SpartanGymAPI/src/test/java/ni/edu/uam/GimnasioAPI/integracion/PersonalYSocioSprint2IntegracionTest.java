package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.dto.AuthResponse;
import ni.edu.uam.GimnasioAPI.dto.LoginRequest;
import ni.edu.uam.GimnasioAPI.dto.RegisterPersonalRequest;
import ni.edu.uam.GimnasioAPI.dto.RegisterRequest;
import ni.edu.uam.GimnasioAPI.exceptions.CedulaDuplicadaException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.services.AuthService;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.services.PersonalService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Sprint 2 contra PostgreSQL real: contraseña temporal obligatoria (HU-05), rol y sucursal en
 * el JWT (HU-05), cambio de sucursal del personal (HU-04 CA3) y cédula única (HU-06 CA3).
 * Sin @Transactional de clase: abriría la sesión de Hibernate antes de fijar el gimnasio.
 * Correos y cédulas aleatorios, en la base desechable de integración.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class PersonalYSocioSprint2IntegracionTest extends IntegracionPostgresBase {

    private static final String CLAVE_TEMPORAL = "ClaveTemporal123!";
    private static final String CLAVE_NUEVA = "ClaveDefinitiva456!";

    @Autowired private PersonalService personalService;
    @Autowired private AuthService authService;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private PersonalRepository personalRepository;
    @Autowired private SocioRepository socioRepository;
    @Autowired private JwtService jwtService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @MockitoBean private NotificacionService notificacionService;

    private UUID crearSucursal(String nombre) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO sucursales (id, gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre)
                VALUES (?, ?, ?, 'Dirección de prueba', 50, '06:00', '22:00')
                """, id, gimnasioPruebasId, nombre);
        return id;
    }

    private String registrarEmpleado(UUID sucursalId) {
        RegisterPersonalRequest request = new RegisterPersonalRequest();
        request.setEmail("recepcion.prueba." + UUID.randomUUID() + "@ejemplo.com");
        request.setPassword(CLAVE_TEMPORAL);
        request.setNombres("Recepción");
        request.setApellidos("De Prueba");
        request.setRol("ROLE_RECEPCIONISTA");
        request.setSucursalId(sucursalId);
        return personalService.registrarPersonal(request).getEmail();
    }

    private AuthResponse login(String email, String clave) {
        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword(clave);
        return authService.login(request);
    }

    private Object claim(String token, String nombre) {
        return ReflectionTestUtils.invokeMethod(jwtService, "extractClaim", token,
                (Function<io.jsonwebtoken.Claims, Object>) c -> c.get(nombre));
    }

    @Test
    void elEmpleadoNuevoEntraConClaveTemporalYDebeCambiarla() {
        String email = registrarEmpleado(crearSucursal("Sede " + UUID.randomUUID()));

        // HU-03 CA2: al guardar, el empleado recibe por correo su usuario, el slug y la clave temporal.
        // El enlace de inicio de sesión lleva el gimnasio, para que la web abra el correcto.
        org.mockito.Mockito.verify(notificacionService).enviarCorreoCredenciales(
                org.mockito.ArgumentMatchers.eq(gimnasioPruebasId), org.mockito.ArgumentMatchers.eq(email),
                org.mockito.ArgumentMatchers.eq("Recepción"), org.mockito.ArgumentMatchers.eq("recepción"),
                org.mockito.ArgumentMatchers.eq("spartan-gym"), org.mockito.ArgumentMatchers.eq(CLAVE_TEMPORAL),
                org.mockito.ArgumentMatchers.endsWith("/login?gimnasio=spartan-gym"));
        assertThat(login(email, CLAVE_TEMPORAL).getDebeCambiarPassword()).isTrue();

        assertThatThrownBy(() -> authService.cambiarPasswordPropia(email, "OtraClave999!", CLAVE_NUEVA))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> authService.cambiarPasswordPropia(email, CLAVE_TEMPORAL, CLAVE_TEMPORAL))
                .isInstanceOf(ReglaNegocioException.class);

        AuthResponse cambio = authService.cambiarPasswordPropia(email, CLAVE_TEMPORAL, CLAVE_NUEVA);
        assertThat(cambio.getDebeCambiarPassword()).isFalse();
        assertThat(login(email, CLAVE_NUEVA).getDebeCambiarPassword()).isFalse();
    }

    @Test
    void elJwtLlevaRolYSucursal() {
        UUID sucursal = crearSucursal("Sucursal JWT");
        AuthResponse sesion = login(registrarEmpleado(sucursal), CLAVE_TEMPORAL);

        assertThat(claim(sesion.getToken(), "rol")).isEqualTo("ROLE_RECEPCIONISTA");
        assertThat(claim(sesion.getToken(), "sucursalId")).isEqualTo(sucursal.toString());
    }

    @Test
    void administracionCambiaLaSucursalYCierraLasSesionesDelEmpleado() {
        UUID origen = crearSucursal("Sucursal origen");
        UUID destino = crearSucursal("Sucursal destino");
        Usuario empleado = usuarioRepository.findByEmailIgnoreCase(registrarEmpleado(origen)).orElseThrow();
        int versionAntes = empleado.getAuthVersion();

        personalService.actualizarSucursal(empleado.getId(), destino);

        assertThat(personalRepository.findById(empleado.getId()).orElseThrow().getSucursal().getId()).isEqualTo(destino);
        assertThat(usuarioRepository.findById(empleado.getId()).orElseThrow().getAuthVersion()).isGreaterThan(versionAntes);
    }

    private RegisterRequest socioConCedula(String cedula) {
        RegisterRequest request = new RegisterRequest();
        request.setEmail("socio.prueba." + UUID.randomUUID() + "@ejemplo.com");
        request.setPassword("ClaveDePrueba123!");
        request.setNombres("Socio");
        request.setApellidos("De Prueba");
        request.setCedula(cedula);
        return request;
    }

    @Test
    void laCedulaSeGuardaNormalizadaYNoSePuedeRepetir() {
        String digitos = String.format("%013d", Math.abs(UUID.randomUUID().getMostSignificantBits() % 10_000_000_000_000L));
        String conGuiones = digitos.substring(0, 3) + "-" + digitos.substring(3, 9) + "-" + digitos.substring(9) + "a";
        AuthResponse creado = authService.register(socioConCedula(conGuiones));
        assertThat(socioRepository.findById(UUID.fromString(creado.getId())).orElseThrow().getCedula())
                .isEqualTo(digitos + "A");

        assertThatThrownBy(() -> authService.register(socioConCedula(digitos + "A")))
                .isInstanceOf(CedulaDuplicadaException.class)
                .hasMessageContaining("cédula");
        // La cédula es opcional: los socios sin cédula no chocan entre sí.
        authService.register(socioConCedula(null));
        authService.register(socioConCedula(" "));
    }
}
