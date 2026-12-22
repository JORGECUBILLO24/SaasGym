package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.services.CuentaPlataformaInicial;
import ni.edu.uam.GimnasioAPI.services.CuentaPlataformaInicial.Resultado;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/**
 * El paso de un superadmin que vive en un gimnasio a una cuenta aparte para la plataforma. Corre
 * solo, al arrancar, en producción: lo que importa es que nunca deje a nadie sin poder entrar.
 */
@ExtendWith(OutputCaptureExtension.class)
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class CuentaPlataformaInicialIntegracionTest extends IntegracionPostgresBase {

    private static final String CLAVE = "ClaveDePrueba123!";
    private static final String CLAVE_NUEVA = "OtraMuyDistinta456!";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private CuentaPlataformaInicial inicial;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private WebApplicationContext contexto;
    @MockitoBean private NotificacionService notificacionService;

    private MockMvc mvc;
    private UUID gimnasio;
    private String hash;
    private String correoPlataforma;

    @BeforeEach
    void preparar() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
        // Las demás pruebas dejan cuentas superadmin en la misma base: aquí se parte sin ninguna.
        jdbc.update("UPDATE usuarios SET rol_id = (SELECT id FROM roles WHERE nombre = 'ROLE_SOCIO') "
                + "WHERE rol_id = (SELECT id FROM roles WHERE nombre = 'ROLE_SUPERADMIN')");
        gimnasio = crearGimnasio();
        hash = passwordEncoder.encode(CLAVE);
        correoPlataforma = "plataforma-" + UUID.randomUUID() + "@integracion.test";
    }

    /** En todos los casos: ni correos ni hashes en el log. */
    @AfterEach
    void nadaSensibleEnElLog(CapturedOutput salida) {
        jdbc.execute("DROP TRIGGER IF EXISTS falla_de_prueba ON personal");
        assertThat(salida.getAll().toLowerCase()).doesNotContain(correoPlataforma, hash.toLowerCase());
        for (String correo : jdbc.queryForList("SELECT email FROM usuarios WHERE gimnasio_id = ?", String.class, gimnasio)) {
            assertThat(salida.getAll()).doesNotContain(correo);
        }
    }

    @Test
    void conLaVariableCreaLaCuentaYPasaLaActualAAdminConTodoLoSuyo() {
        Cuenta actual = crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);
        ficha(actual.id());
        UUID rutina = rutinaAsignadaPor(actual.id());
        UUID venta = ventaCobradaPor(actual.id());
        UUID cambio = cambioHechoPor(actual);

        assertThat(inicial.asegurar(correoPlataforma)).isEqualTo(Resultado.CREADA);

        Map<String, Object> despues = cuenta(actual.correo());
        assertThat(despues).containsEntry("id", actual.id()).containsEntry("gimnasio_id", gimnasio)
                .containsEntry("password_hash", hash).containsEntry("rol", "ROLE_ADMIN")
                .containsEntry("activo", true).containsEntry("debe_cambiar_password", false).containsEntry("auth_version", 1);
        assertThat(jdbc.queryForObject("SELECT entrenador_id FROM rutinas WHERE id = ?", UUID.class, rutina)).isEqualTo(actual.id());
        assertThat(jdbc.queryForObject("SELECT vendedor_id FROM ventas_productos WHERE id = ?", UUID.class, venta)).isEqualTo(actual.id());
        assertThat(jdbc.queryForObject("SELECT actor_id FROM socio_cambios WHERE id = ?", UUID.class, cambio)).isEqualTo(actual.id());
        assertThat(jdbc.queryForObject("SELECT nombres FROM personal WHERE usuario_id = ?", String.class, actual.id())).isEqualTo("Ana");

        Map<String, Object> nueva = cuenta(correoPlataforma);
        assertThat(nueva).containsEntry("gimnasio_id", Gimnasio.PLATAFORMA_ID).containsEntry("password_hash", hash)
                .containsEntry("rol", "ROLE_SUPERADMIN").containsEntry("activo", true)
                .containsEntry("debe_cambiar_password", true).containsEntry("correo_verificado", true);
        assertThat(fichas((UUID) nueva.get("id"))).isZero();
    }

    @Test
    void alArrancarUsaElCorreoDeLaConfiguracion() {
        crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);
        Object configurado = ReflectionTestUtils.getField(inicial, "correoConfigurado");
        ReflectionTestUtils.setField(inicial, "correoConfigurado", correoPlataforma);
        ReflectionTestUtils.setField(inicial, "revisarAlArrancar", true);
        try {
            inicial.run(null);
        } finally {
            ReflectionTestUtils.setField(inicial, "correoConfigurado", configurado);
            ReflectionTestUtils.setField(inicial, "revisarAlArrancar", false);
        }

        assertThat(cuenta(correoPlataforma)).containsEntry("rol", "ROLE_SUPERADMIN");
    }

    @Test
    void lasDosCuentasEntranCadaUnaPorSuPuerta() throws Exception {
        Cuenta actual = crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);
        inicial.asegurar(correoPlataforma);

        entrarEnGimnasio(actual.correo()).andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("ROLE_ADMIN"));
        mvc.perform(get("/api/personal").header("Authorization", actual.token())).andExpect(status().isUnauthorized());

        String sesion = token(entrarEnPlataforma(CLAVE).andExpect(status().isOk())
                .andExpect(jsonPath("$.debeCambiarPassword").value(true)));
        mvc.perform(get("/api/plataforma/gimnasios").header("Authorization", sesion)
                        .header("Accept", "application/json, application/problem+json"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("CAMBIO_PASSWORD_REQUERIDO"));
        String definitiva = token(mvc.perform(post("/api/auth/cambiar-password").header("Authorization", sesion)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordActual\":\"%s\",\"passwordNueva\":\"%s\"}".formatted(CLAVE, CLAVE_NUEVA)))
                .andExpect(status().isOk()));
        mvc.perform(get("/api/plataforma/gimnasios").header("Authorization", definitiva)).andExpect(status().isOk());

        // La del gimnasio sigue con la suya, y nadie averigua el correo de la plataforma por el log.
        entrarEnGimnasio(actual.correo()).andExpect(status().isOk());
        mvc.perform(post("/api/auth/forgot-password").header("X-Gimnasio-Slug", "gym-" + gimnasio)
                .header("X-Forwarded-For", "ip-" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + correoPlataforma + "\"}")).andExpect(status().isOk());
    }

    @Test
    void sinFichaDePersonalSeLeCreaUna() {
        Cuenta actual = crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);

        inicial.asegurar(correoPlataforma);

        assertThat(jdbc.queryForObject("SELECT gimnasio_id FROM personal WHERE usuario_id = ?", UUID.class, actual.id()))
                .isEqualTo(gimnasio);
    }

    @Test
    void sinLaVariableNoCambiaNadaYSeCreaEnElSiguienteArranque() {
        Cuenta actual = crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);

        assertThat(inicial.asegurar("")).isEqualTo(Resultado.FALTA_VARIABLE);
        assertThat(inicial.asegurar(null)).isEqualTo(Resultado.FALTA_VARIABLE);
        sinCambios(actual);

        // Con mayúsculas y espacios de más: se guarda como lo busca el login.
        assertThat(inicial.asegurar("  " + correoPlataforma.toUpperCase() + " ")).isEqualTo(Resultado.CREADA);
        assertThat(cuenta(correoPlataforma)).containsEntry("rol", "ROLE_SUPERADMIN");
    }

    @Test
    void conUnCorreoMalEscritoOEnUsoNoCambiaNada() {
        Cuenta actual = crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);
        Cuenta socio = crearCuenta(crearGimnasio(), "ROLE_SOCIO");

        assertThat(inicial.asegurar(correoPlataforma.replace("@", " "))).isEqualTo(Resultado.CORREO_NO_VALIDO);
        assertThat(inicial.asegurar(socio.correo().toUpperCase())).isEqualTo(Resultado.CORREO_EN_USO);
        assertThat(inicial.asegurar(actual.correo())).isEqualTo(Resultado.CORREO_EN_USO);

        sinCambios(actual);
        assertThat(enPlataforma()).isZero();
    }

    @Test
    void conVariosSuperadminsNoAdivinaDeQuienCopiar() {
        Cuenta uno = crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);
        Cuenta otro = crearCuenta(crearGimnasio(), "ROLE_SUPERADMIN", hash);

        assertThat(inicial.asegurar(correoPlataforma)).isEqualTo(Resultado.VARIOS_SUPERADMINS);

        sinCambios(uno);
        sinCambios(otro);
        assertThat(enPlataforma()).isZero();
    }

    @Test
    void sinNingunSuperadminActivoNoCreaNada() {
        Cuenta inactivo = crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);
        jdbc.update("UPDATE usuarios SET activo = FALSE WHERE id = ?", inactivo.id());

        assertThat(inicial.asegurar(correoPlataforma)).isEqualTo(Resultado.SIN_SUPERADMIN);

        assertThat(cuenta(inactivo.correo())).containsEntry("rol", "ROLE_SUPERADMIN");
        assertThat(enPlataforma()).isZero();
    }

    @Test
    void enElSegundoArranqueNoDuplicaAunqueLaVariableCambie() {
        crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);
        inicial.asegurar(correoPlataforma);

        assertThat(inicial.asegurar(correoPlataforma)).isEqualTo(Resultado.YA_EXISTIA);
        assertThat(inicial.asegurar("otra-" + correoPlataforma)).isEqualTo(Resultado.YA_EXISTIA);
        assertThat(inicial.asegurar("")).isEqualTo(Resultado.YA_EXISTIA);

        assertThat(enPlataforma()).isEqualTo(1);
        assertThat(cuenta(correoPlataforma)).containsEntry("auth_version", 0);
    }

    @Test
    void siYaHayCuentaDePlataformaLosSuperadminsDeGimnasioPasanAAdmin() {
        crearCuenta(Gimnasio.PLATAFORMA_ID, "ROLE_SUPERADMIN");
        Cuenta rezagado = crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);

        assertThat(inicial.asegurar("")).isEqualTo(Resultado.YA_EXISTIA);

        assertThat(cuenta(rezagado.correo())).containsEntry("rol", "ROLE_ADMIN").containsEntry("auth_version", 1);
        assertThat(fichas(rezagado.id())).isEqualTo(1);
    }

    @Test
    void conLaCuentaDePlataformaInactivaNoDegradaANadie() {
        Cuenta apagada = crearCuenta(Gimnasio.PLATAFORMA_ID, "ROLE_SUPERADMIN");
        jdbc.update("UPDATE usuarios SET activo = FALSE WHERE id = ?", apagada.id());
        Cuenta actual = crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);

        assertThat(inicial.asegurar(correoPlataforma)).isEqualTo(Resultado.INACTIVA);

        sinCambios(actual);
        assertThat(enPlataforma()).isEqualTo(1);
    }

    @Test
    void dosArranquesALaVezCreanUnaSola() throws Exception {
        crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            Future<Resultado> a = hilos.submit(() -> {
                salida.await();
                return inicial.asegurar(correoPlataforma);
            });
            Future<Resultado> b = hilos.submit(() -> {
                salida.await();
                return inicial.asegurar(correoPlataforma);
            });
            salida.countDown();

            assertThat(List.of(a.get(), b.get())).containsExactlyInAnyOrder(Resultado.CREADA, Resultado.YA_EXISTIA);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(enPlataforma()).isEqualTo(1);
    }

    @Test
    void siLaBaseFallaAMitadNoQuedaNadaAMedias(CapturedOutput salida) {
        Cuenta actual = crearCuenta(gimnasio, "ROLE_SUPERADMIN", hash);
        // Falla al crear la ficha, con la cuenta de plataforma ya insertada, y con el correo en el mensaje.
        jdbc.execute("""
                CREATE OR REPLACE FUNCTION falla_de_prueba() RETURNS trigger AS $$
                BEGIN RAISE EXCEPTION 'llave duplicada (email)=(%s)'; END $$ LANGUAGE plpgsql
                """.formatted(correoPlataforma));
        jdbc.execute("CREATE TRIGGER falla_de_prueba BEFORE INSERT ON personal FOR EACH ROW EXECUTE FUNCTION falla_de_prueba()");

        assertThat(inicial.asegurar(correoPlataforma)).isEqualTo(Resultado.ERROR);

        sinCambios(actual);
        assertThat(enPlataforma()).isZero();
        assertThat(salida.getAll()).contains("La cuenta de plataforma no se creó");
    }

    private void sinCambios(Cuenta cuenta) {
        assertThat(cuenta(cuenta.correo())).containsEntry("rol", "ROLE_SUPERADMIN").containsEntry("auth_version", 0)
                .containsEntry("activo", true);
        assertThat(fichas(cuenta.id())).isZero();
    }

    private Map<String, Object> cuenta(String correo) {
        return jdbc.queryForMap("SELECT u.*, r.nombre AS rol FROM usuarios u JOIN roles r ON r.id = u.rol_id WHERE u.email = ?", correo);
    }

    private int enPlataforma() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM usuarios u JOIN roles r ON r.id = u.rol_id "
                + "WHERE u.gimnasio_id = ? AND r.nombre = 'ROLE_SUPERADMIN'", Integer.class, Gimnasio.PLATAFORMA_ID);
    }

    private int fichas(UUID usuario) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM personal WHERE usuario_id = ?", Integer.class, usuario);
    }

    private void ficha(UUID usuario) {
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Ana', 'Prueba')", usuario, gimnasio);
    }

    private UUID socio() {
        UUID id = crearCuenta(gimnasio, "ROLE_SOCIO").id();
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Socio', 'Prueba')", id, gimnasio);
        return id;
    }

    private UUID rutinaAsignadaPor(UUID entrenador) {
        return jdbc.queryForObject("INSERT INTO rutinas (gimnasio_id, socio_id, entrenador_id, nombre) VALUES (?, ?, ?, 'Fuerza') RETURNING id",
                UUID.class, gimnasio, socio(), entrenador);
    }

    private UUID ventaCobradaPor(UUID vendedor) {
        UUID sucursal = jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, 'Principal', 'Managua', 50, '06:00', '22:00') RETURNING id", UUID.class, gimnasio);
        return jdbc.queryForObject("""
                INSERT INTO ventas_productos (gimnasio_id, numero_factura, sucursal_id, vendedor_id, cliente_nombre, metodo_pago, subtotal, impuesto, total)
                VALUES (?, ?, ?, ?, 'Cliente', 'Efectivo', 10, 0, 10) RETURNING id
                """, UUID.class, gimnasio, "F-" + UUID.randomUUID(), sucursal, vendedor);
    }

    private UUID cambioHechoPor(Cuenta actor) {
        return jdbc.queryForObject("INSERT INTO socio_cambios (gimnasio_id, socio_id, actor_id, actor_email, campos) "
                + "VALUES (?, ?, ?, ?, 'telefono') RETURNING id", UUID.class, gimnasio, socio(), actor.id(), actor.correo());
    }

    private ResultActions entrarEnGimnasio(String correo) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\",\"gimnasioSlug\":\"gym-%s\"}".formatted(correo, CLAVE, gimnasio)));
    }

    private ResultActions entrarEnPlataforma(String password) throws Exception {
        return mvc.perform(post("/api/auth/plataforma/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(correoPlataforma, password)));
    }

    private String token(ResultActions respuesta) throws Exception {
        return "Bearer " + objectMapper.readTree(respuesta.andReturn().getResponse().getContentAsString()).get("token").asString();
    }
}
