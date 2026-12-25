package ni.edu.uam.GimnasioAPI.security;

import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.services.PersonalService;
import ni.edu.uam.GimnasioAPI.services.TenantLookupService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Criterios de aceptación del Sprint 2 (HU-04 y HU-05) probados contra la API real:
 * seguridad, filtros y controladores de Spring, con los repositorios simulados.
 * Solo usa datos de prueba: correos @ejemplo.test y contraseñas inventadas.
 *
 * Los casos 2, 6 (correo) y 7 ya tenían pruebas propias:
 * SocioSucursalTest, AuthRegistroPrivacidadTest y AislamientoGimnasiosIntegracionTest.
 */
@SpringBootTest
class CriteriosSprint2Test {

    private static final String SLUG = "spartan-gym";
    private static final UUID GIMNASIO = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String CORREO_SOCIO = "socio.prueba@ejemplo.test";
    private static final String CLAVE_CORRECTA = "ClaveDePrueba2026!";

    @Autowired private WebApplicationContext contexto;
    @Autowired private JwtService jwtService;
    @Autowired private PasswordEncoder passwordEncoder;

    @MockitoBean private UsuarioRepository usuarioRepository;
    @MockitoBean private TenantLookupService tenantLookupService;
    @MockitoBean private PersonalService personalService;
    @MockitoBean private AlmacenIntentosRateLimit almacenIntentosRateLimit;
    // Sin base de datos: el login busca la sucursal del usuario para ponerla en el JWT.
    @MockitoBean private PersonalRepository personalRepository;
    @MockitoBean private SocioRepository socioRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
        when(tenantLookupService.buscarGimnasioActivoPorSlug(SLUG)).thenReturn(Optional.of(GIMNASIO));
    }

    @AfterEach
    void restaurarVencimiento() {
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", 86_400_000L);
    }

    private static Usuario usuarioDePrueba(String rol) {
        Rol r = new Rol();
        r.setNombre(rol);
        Usuario u = new Usuario();
        u.setId(UUID.randomUUID());
        u.setEmail(CORREO_SOCIO);
        u.setRol(r);
        u.setActivo(true);
        u.setGimnasioId(GIMNASIO);
        return u;
    }

    // ─── HU-04 · CA3: solo administración cambia el rol ───────────────────────

    private void cambiarRolComo(String rolDeQuienPide, int estadoEsperado) throws Exception {
        mockMvc.perform(patch("/api/personal/{id}/rol", UUID.randomUUID())
                        .with(user("quien.pide@ejemplo.test").roles(rolDeQuienPide))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rol\":\"ROLE_ENTRENADOR\"}"))
                .andExpect(status().is(estadoEsperado));
    }

    @Test
    @DisplayName("HU-04 CA3: el administrador puede cambiar el rol de un empleado")
    void administradorPuedeCambiarRol() throws Exception {
        cambiarRolComo("ADMIN", 200);
    }

    @Test
    @DisplayName("HU-04 CA3: el superadministrador de la plataforma no toca al personal de un gimnasio (403)")
    void superadministradorNoPuedeCambiarRol() throws Exception {
        cambiarRolComo("SUPERADMIN", 403);
    }

    @Test
    @DisplayName("HU-04 CA3: una recepcionista no puede cambiar roles (403)")
    void recepcionistaNoPuedeCambiarRol() throws Exception {
        cambiarRolComo("RECEPCIONISTA", 403);
    }

    @Test
    @DisplayName("HU-04 CA3: un entrenador no puede cambiar roles (403)")
    void entrenadorNoPuedeCambiarRol() throws Exception {
        cambiarRolComo("ENTRENADOR", 403);
    }

    @Test
    @DisplayName("HU-04 CA3: un socio no puede cambiar roles (403)")
    void socioNoPuedeCambiarRol() throws Exception {
        cambiarRolComo("SOCIO", 403);
    }

    @Test
    @DisplayName("HU-04 CA3: recepción no puede cambiar la sucursal de un empleado (403)")
    void soloAdministracionCambiaSucursal() throws Exception {
        mockMvc.perform(patch("/api/personal/{id}/sucursal", UUID.randomUUID())
                        .with(user("recepcion@ejemplo.test").roles("RECEPCIONISTA"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sucursalId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isForbidden());
    }

    // ─── HU-05 · CA1: el JWT identifica al gimnasio ───────────────────────────

    @Test
    @DisplayName("HU-05 CA1: el JWT emitido al iniciar sesión lleva el gimnasio y el correo")
    void jwtLlevaGimnasioYCorreo() {
        String token = jwtService.generateToken(new UserDetailsImpl(usuarioDePrueba("ROLE_RECEPCIONISTA")));

        assertThat(jwtService.extractUsername(token)).isEqualTo(CORREO_SOCIO);
        assertThat(jwtService.extractGimnasioId(token)).isEqualTo(GIMNASIO);
    }

    @Test
    @DisplayName("HU-05 CA1: un login válido responde con token y rol")
    void loginValidoDevuelveTokenYRol() throws Exception {
        Usuario socio = usuarioDePrueba("ROLE_SOCIO");
        socio.setPasswordHash(passwordEncoder.encode(CLAVE_CORRECTA));
        when(usuarioRepository.findByEmail(CORREO_SOCIO)).thenReturn(Optional.of(socio));
        when(usuarioRepository.findByEmailIgnoreCase(CORREO_SOCIO)).thenReturn(Optional.of(socio));

        mockMvc.perform(post("/api/auth/login")
                        .header(TenantContextFilter.SLUG_HEADER, SLUG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + CORREO_SOCIO + "\",\"password\":\"" + CLAVE_CORRECTA + "\",\"gimnasioSlug\":\"" + SLUG + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.rol").value("ROLE_SOCIO"));
    }

    @Test
    @DisplayName("HU-05 CA1: el JWT lleva también el rol (la sucursal: PersonalYSocioSprint2IntegracionTest)")
    void jwtLlevaRolYSucursal() {
        String token = jwtService.generateToken(new UserDetailsImpl(usuarioDePrueba("ROLE_RECEPCIONISTA")));
        String rol = ReflectionTestUtils.invokeMethod(jwtService, "extractClaim", token,
                (java.util.function.Function<io.jsonwebtoken.Claims, Object>) c -> c.get("rol"));
        assertThat(rol).isEqualTo("ROLE_RECEPCIONISTA");
    }

    // ─── HU-05 · CA2: credenciales inválidas, siempre el mismo mensaje ────────

    private String intentarLogin(String correo, String clave) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                        .header(TenantContextFilter.SLUG_HEADER, SLUG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + correo + "\",\"password\":\"" + clave + "\",\"gimnasioSlug\":\"" + SLUG + "\"}"))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
    }

    @Test
    @DisplayName("HU-05 CA2: contraseña incorrecta y correo inexistente dan el mismo mensaje genérico")
    void credencialesInvalidasMismoMensaje() throws Exception {
        Usuario socio = usuarioDePrueba("ROLE_SOCIO");
        socio.setPasswordHash(passwordEncoder.encode(CLAVE_CORRECTA));
        when(usuarioRepository.findByEmail(CORREO_SOCIO)).thenReturn(Optional.of(socio));
        when(usuarioRepository.findByEmail("no.existe@ejemplo.test")).thenReturn(Optional.empty());

        String claveIncorrecta = intentarLogin(CORREO_SOCIO, "ClaveEquivocada2026!");
        String correoInexistente = intentarLogin("no.existe@ejemplo.test", "ClaveEquivocada2026!");

        assertThat(claveIncorrecta).contains("Correo o contraseña incorrectos.");
        assertThat(correoInexistente).contains("Correo o contraseña incorrectos.");
        // No debe revelar si el correo existe: mismo detalle en ambos casos.
        assertThat(detalle(claveIncorrecta)).isEqualTo(detalle(correoInexistente));
    }

    private static String detalle(String json) {
        int i = json.indexOf("\"detail\"");
        return i < 0 ? json : json.substring(i, json.indexOf('"', json.indexOf(':', i) + 2) + 1);
    }

    // ─── HU-05 · CA3: un token vencido se rechaza con 401 ─────────────────────

    @Test
    @DisplayName("HU-05 CA3: un token vencido se rechaza con 401")
    void tokenVencidoDa401() throws Exception {
        Usuario admin = usuarioDePrueba("ROLE_ADMIN");
        when(usuarioRepository.findByEmail(anyString())).thenReturn(Optional.of(admin));
        ReflectionTestUtils.setField(jwtService, "jwtExpiration", -60_000L); // venció hace un minuto
        String tokenVencido = jwtService.generateToken(new UserDetailsImpl(admin));

        mockMvc.perform(get("/api/reportes/resumen")
                        .header("Authorization", "Bearer " + tokenVencido)
                        .header(TenantContextFilter.SLUG_HEADER, SLUG))
                .andExpect(status().isUnauthorized());
    }

    // ─── HU-06 · CA3: cédula repetida ─────────────────────────────────────────

    @Test
    @DisplayName("HU-06 CA3: registrar un socio con cédula repetida se rechaza con 409 CEDULA_DUPLICADA")
    void cedulaRepetidaSeRechaza() {
        // Sin base de datos el registro (transaccional) no corre por HTTP; se prueba el servicio.
        // Contra PostgreSQL real lo cubre PersonalYSocioSprint2IntegracionTest.
        org.mockito.Mockito.reset(socioRepository);
        when(socioRepository.existsByCedula("0010101900001A")).thenReturn(true);
        ni.edu.uam.GimnasioAPI.services.AuthService servicio = new ni.edu.uam.GimnasioAPI.services.AuthService(
                usuarioRepository, socioRepository,
                org.mockito.Mockito.mock(ni.edu.uam.GimnasioAPI.repositories.SucursalRepository.class),
                org.mockito.Mockito.mock(ni.edu.uam.GimnasioAPI.repositories.RolRepository.class),
                passwordEncoder, jwtService,
                org.mockito.Mockito.mock(org.springframework.security.authentication.AuthenticationManager.class),
                org.mockito.Mockito.mock(ni.edu.uam.GimnasioAPI.services.NotificacionService.class),
                tenantLookupService, personalRepository,
                org.mockito.Mockito.mock(ni.edu.uam.GimnasioAPI.services.VerificacionCorreoService.class),
                org.mockito.Mockito.mock(ni.edu.uam.GimnasioAPI.services.LimitesPlanService.class),
                org.mockito.Mockito.mock(ni.edu.uam.GimnasioAPI.services.SegundoFactorService.class));
        ni.edu.uam.GimnasioAPI.dto.RegisterRequest request = new ni.edu.uam.GimnasioAPI.dto.RegisterRequest();
        request.setNombres("Socio");
        request.setApellidos("De Prueba");
        request.setEmail("nuevo@ejemplo.test");
        request.setPassword(CLAVE_CORRECTA);
        request.setCedula("001-010190-0001a");

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> servicio.register(request))
                .isInstanceOfSatisfying(ni.edu.uam.GimnasioAPI.exceptions.CedulaDuplicadaException.class, e -> {
                    assertThat(e.getStatus().value()).isEqualTo(409);
                    assertThat(e.getCodigo()).isEqualTo("CEDULA_DUPLICADA");
                });
    }
}
