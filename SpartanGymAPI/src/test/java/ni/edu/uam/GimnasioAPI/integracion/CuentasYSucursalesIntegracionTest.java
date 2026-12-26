package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.services.AsistenciaService;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.context.WebApplicationContext;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/** Contraseñas puestas por el personal, y el alcance de sucursal en check-in e inicio del socio. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class CuentasYSucursalesIntegracionTest extends IntegracionPostgresBase {

    private static final String INICIAL = "ClaveInicial123!";
    private static final String NUEVA = "ClaveDelSocio456!";
    private static final String OTRA = "ClaveDeRecepcion789!";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private AsistenciaService asistenciaService;
    @Autowired private WebApplicationContext contexto;
    @MockitoBean private NotificacionService notificacionService;

    private MockMvc mvc;
    private UUID central;
    private UUID norte;
    private Cuenta admin;
    private Cuenta recepcion;
    private final List<UUID> sociosCreados = new ArrayList<>();

    @BeforeEach
    void preparar() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
        jdbc.update("DELETE FROM auth_rate_limit_intentos");
        central = sucursal();
        norte = sucursal();
        admin = crearCuenta(gimnasioPruebasId, "ROLE_ADMIN", passwordEncoder.encode(INICIAL));
        recepcion = personal("ROLE_RECEPCIONISTA", central);
    }

    /** La base es compartida y los reportes cuentan las entradas del gimnasio: se quitan las de aquí. */
    @AfterEach
    void borrarEntradas() {
        sociosCreados.forEach(id -> jdbc.update("DELETE FROM asistencias WHERE socio_id = ?", id));
    }

    // ---- Contraseñas temporales ----

    @Test
    void laCuentaQueCreaElPersonalEntraConClaveTemporal() throws Exception {
        String correo = registrar(recepcion.token());

        Respuesta sesion = login(correo, INICIAL);
        assertThat(sesion.cuerpo()).contains("\"debeCambiarPassword\":true");
        assertThat(enviar(get("/api/operacion/me"), sesion.token()).codigo()).isEqualTo(403);
    }

    @Test
    void quienCreaSuPropiaCuentaNoRecibeClaveTemporal() throws Exception {
        String correo = registrar(null);

        assertThat(temporal(correo)).isFalse();
    }

    @Test
    void cambiarLaClaveDeUnSocioLaDejaTemporalCierraSusSesionesYLeAvisa() throws Exception {
        Cuenta socio = socio(central);

        Respuesta cambio = cambiarClave(recepcion, socio, OTRA);
        assertThat(cambio.codigo()).isEqualTo(200);
        assertThat(cambio.cuerpo()).doesNotContain(OTRA);

        assertThat(enviar(get("/api/operacion/me"), socio.token()).codigo()).isEqualTo(401);
        Respuesta sesion = login(socio.correo(), OTRA);
        assertThat(sesion.cuerpo()).contains("\"debeCambiarPassword\":true");

        Respuesta propia = enviar(post("/api/auth/cambiar-password").contentType(MediaType.APPLICATION_JSON)
                .content("{\"passwordActual\":\"%s\",\"passwordNueva\":\"%s\"}".formatted(OTRA, NUEVA)), sesion.token());
        assertThat(propia.codigo()).isEqualTo(200);

        // La que puso recepción deja de servir en cuanto el socio elige la suya.
        assertThat(login(socio.correo(), OTRA).codigo()).isEqualTo(400);
        org.mockito.Mockito.verify(notificacionService).registrarNotificacion(
                org.mockito.ArgumentMatchers.argThat(u -> u.getId().equals(socio.id())),
                org.mockito.ArgumentMatchers.eq("SEGURIDAD"),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    @Test
    void recepcionNoCambiaLaClaveDeUnSocioDeOtraSucursal() throws Exception {
        assertThat(cambiarClave(recepcion, socio(norte), OTRA).codigo()).isEqualTo(403);
    }

    // ---- Administradores ----

    @Test
    void unAdministradorNoCambiaLaClaveDeOtro() throws Exception {
        Cuenta otro = crearCuenta(gimnasioPruebasId, "ROLE_ADMIN", passwordEncoder.encode(INICIAL));

        assertThat(cambiarClave(admin, otro, OTRA).codigo()).isEqualTo(403);
        assertThat(login(otro.correo(), INICIAL).codigo()).isEqualTo(200);
    }

    @Test
    void unAdministradorSigueCambiandoLaSuyaYLaDelResto() throws Exception {
        assertThat(cambiarClave(admin, recepcion, OTRA).codigo()).isEqualTo(200);
        assertThat(cambiarClave(admin, socio(norte), OTRA).codigo()).isEqualTo(200);
        assertThat(cambiarClave(admin, admin, OTRA).codigo()).isEqualTo(200);
    }

    // ---- Sucursal ----

    @Test
    void elCheckInManualRespetaLaSucursal() throws Exception {
        assertThat(checkIn(recepcion, socio(norte)).codigo()).isEqualTo(403);
        assertThat(checkIn(recepcion, socio(central)).codigo()).isEqualTo(200);
        assertThat(checkIn(admin, socio(norte)).codigo()).isEqualTo(200);
    }

    @Test
    void elCheckInPorElQrDeUnaPuertaRespetaLaSucursal() throws Exception {
        Cuenta ajeno = socio(norte);
        String qr = qrDePuerta(central, false);

        Respuesta rechazo = escanear(ajeno, qr);
        assertThat(rechazo.codigo()).isEqualTo(400);
        assertThat(rechazo.cuerpo()).contains("Esta puerta es de otra sucursal");
        assertThat(asistencias(ajeno)).isZero();
        assertThat(escanear(ajeno, qrDePuerta(central, true)).codigo()).isEqualTo(200);

        assertThat(escanear(socio(central), qr).codigo()).isEqualTo(200);
    }

    /** En recepción hay quien lo atienda: ahí sí entra el que está de visita. */
    @Test
    void elQrDeRecepcionLeSirveAlSocioDeOtraSucursal() throws Exception {
        Cuenta ajeno = socio(norte);
        String qr = asistenciaService.generarQrValidacionWeb(recepcion.correo()).getToken();

        assertThat(escanear(ajeno, qr).codigo()).isEqualTo(200);
        assertThat(asistencias(ajeno)).isEqualTo(1);
    }

    @Test
    void elInicioDeUnSocioRespetaLaSucursal() throws Exception {
        Cuenta propio = socio(central);
        Cuenta ajeno = socio(norte);
        Cuenta entrenador = personal("ROLE_ENTRENADOR", central);

        for (Cuenta deCentral : new Cuenta[] {recepcion, entrenador}) {
            assertThat(inicio(deCentral, ajeno).codigo()).isEqualTo(403);
            assertThat(inicio(deCentral, propio).codigo()).isEqualTo(200);
        }
        assertThat(inicio(admin, ajeno).codigo()).isEqualTo(200);
        assertThat(inicio(ajeno, ajeno).codigo()).isEqualTo(200);
    }

    // ---- Apoyos ----

    private record Respuesta(int codigo, String cuerpo) {
        String token() {
            var m = java.util.regex.Pattern.compile("\"token\":\"([^\"]+)\"").matcher(cuerpo);
            return m.find() ? "Bearer " + m.group(1) : null;
        }
    }

    private Respuesta enviar(MockHttpServletRequestBuilder pedido, String token) throws Exception {
        if (token != null) {
            pedido.header("Authorization", token);
        }
        var respuesta = mvc.perform(pedido.header("X-Gimnasio-Slug", "spartan-gym")).andReturn().getResponse();
        // La petición limpia el gimnasio al terminar; la prueba sigue necesitándolo.
        establecerGimnasioDePrueba();
        return new Respuesta(respuesta.getStatus(), respuesta.getContentAsString());
    }

    private String registrar(String token) throws Exception {
        String correo = "socio-" + UUID.randomUUID() + "@integracion.test";
        Respuesta alta = enviar(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s","nombres":"Socio","apellidos":"Nuevo","cedula":"%s","sucursalId":"%s"}
                """.formatted(correo, INICIAL, UUID.randomUUID().toString().substring(0, 18), central)), token);
        assertThat(alta.codigo()).as(alta.cuerpo()).isEqualTo(200);
        return correo;
    }

    private Respuesta login(String correo, String clave) throws Exception {
        return enviar(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\",\"gimnasioSlug\":\"spartan-gym\"}".formatted(correo, clave)), null);
    }

    private Respuesta cambiarClave(Cuenta actor, Cuenta objetivo, String clave) throws Exception {
        return enviar(put("/api/usuarios/{id}/password", objetivo.id()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"password\":\"%s\"}".formatted(clave)), actor.token());
    }

    private Respuesta checkIn(Cuenta actor, Cuenta socio) throws Exception {
        return enviar(post("/api/asistencias/check-in").contentType(MediaType.APPLICATION_JSON)
                .content("{\"idSocio\":\"%s\"}".formatted(socio.id())), actor.token());
    }

    private Respuesta escanear(Cuenta socio, String qr) throws Exception {
        return enviar(post("/api/asistencias/check-in-qr-web").contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\"}".formatted(qr)), socio.token());
    }

    private String qrDePuerta(UUID sucursal, boolean paraTodas) {
        UUID puerta = jdbc.queryForObject("INSERT INTO claves_acceso (gimnasio_id, tipo, nombre, sucursal_id, todas_las_sucursales, huella, termina_en) "
                + "VALUES (?, 'PUERTA', 'Entrada', ?, ?, ?, '0000') RETURNING id", UUID.class, gimnasioPruebasId, sucursal, paraTodas, UUID.randomUUID().toString());
        return asistenciaService.generarQrPuerta(puerta).getToken();
    }

    private Respuesta inicio(Cuenta actor, Cuenta socio) throws Exception {
        return enviar(get("/api/dashboard/inicio/{id}", socio.id()), actor.token());
    }

    private boolean temporal(String correo) {
        return jdbc.queryForObject("SELECT debe_cambiar_password FROM usuarios WHERE email = ?", Boolean.class, correo);
    }

    private int asistencias(Cuenta socio) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM asistencias WHERE socio_id = ?", Integer.class, socio.id());
    }

    private UUID sucursal() {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO sucursales (id, gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre)
                VALUES (?, ?, ?, 'Dirección de prueba', 50, '06:00', '22:00')
                """, id, gimnasioPruebasId, "Sede " + id);
        return id;
    }

    private Cuenta socio(UUID sucursal) {
        Cuenta cuenta = crearCuenta(gimnasioPruebasId, "ROLE_SOCIO", passwordEncoder.encode(INICIAL));
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Socio', 'Prueba', ?)",
                cuenta.id(), gimnasioPruebasId, sucursal);
        sociosCreados.add(cuenta.id());
        return cuenta;
    }

    private Cuenta personal(String rol, UUID sucursal) {
        Cuenta cuenta = crearCuenta(gimnasioPruebasId, rol, passwordEncoder.encode(INICIAL));
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Ana', 'Prueba', ?)",
                cuenta.id(), gimnasioPruebasId, sucursal);
        return cuenta;
    }
}
