package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/**
 * Escenario común del registro de entrenamiento: gimnasios, socios y rutinas propios de cada
 * prueba, que se borran al terminar. Las peticiones pasan por los filtros reales (token,
 * gimnasio y roles), porque ahí es donde se separan los datos de cada quien.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
abstract class EntrenamientosPostgresBase extends IntegracionPostgresBase {

    /** Una cuenta con su sesión iniciada. */
    record Cuenta(UUID id, UUID gimnasioId, String correo, String autorizacion) {
    }

    @Autowired protected JdbcTemplate jdbc;
    @Autowired protected ObjectMapper json;
    @Autowired private JwtService jwtService;
    @Autowired private WebApplicationContext contexto;

    protected MockMvc mvc;
    protected UUID gimnasioA;
    /** Ejercicios de la biblioteca sin asistencia, en orden de id. */
    protected List<Long> ejercicios;
    private final List<UUID> gimnasios = new ArrayList<>();

    @BeforeEach
    void prepararEscenario() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
        gimnasioA = crearGimnasio();
        ejercicios = jdbc.queryForList(
                "SELECT id FROM ejercicios WHERE codigo IN ('0025', '0027', '0043') ORDER BY id", Long.class);
    }

    @AfterEach
    void borrarEscenario() {
        FechaNegocio.restablecer();
        for (UUID gimnasio : gimnasios) {
            for (String tabla : List.of("rutinas", "socios", "personal", "usuarios")) {
                jdbc.update("DELETE FROM " + tabla + " WHERE gimnasio_id = ?", gimnasio);
            }
            jdbc.update("DELETE FROM gimnasios WHERE id = ?", gimnasio);
        }
    }

    protected UUID crearGimnasio() {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO gimnasios (id, nombre_comercial, correo, slug) VALUES (?, ?, ?, ?)",
                id, "Gym IT " + id, id + "@integracion.test", "gym-it-" + id);
        gimnasios.add(id);
        return id;
    }

    protected Cuenta crearCuentaEn(UUID gimnasio, String rolNombre) {
        UUID id = UUID.randomUUID();
        String correo = "it-ent-" + id + "@integracion.test";
        int rolId = jdbc.queryForObject("SELECT id FROM roles WHERE nombre = ?", Integer.class, rolNombre);
        jdbc.update("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo) "
                + "VALUES (?, ?, ?, 'hash', ?, TRUE)", id, gimnasio, correo, rolId);
        Rol rol = new Rol();
        rol.setId(rolId);
        rol.setNombre(rolNombre);
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setGimnasioId(gimnasio);
        usuario.setEmail(correo);
        usuario.setPasswordHash("hash");
        usuario.setRol(rol);
        return new Cuenta(id, gimnasio, correo, "Bearer " + jwtService.generateToken(new UserDetailsImpl(usuario)));
    }

    protected Cuenta crearSocio(UUID gimnasio) {
        Cuenta cuenta = crearCuentaEn(gimnasio, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, estado_acceso) "
                + "VALUES (?, ?, 'Socio', 'IT', 'Activo')", cuenta.id(), gimnasio);
        return cuenta;
    }

    /** Rutina con esos ejercicios; {@code series} nulo = la rutina no dice cuántas. */
    protected UUID crearRutina(Cuenta socio, String nombre, Integer series, Long... ids) {
        UUID entrenador = crearCuentaEn(socio.gimnasioId(), "ROLE_ENTRENADOR").id();
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Coach', 'IT')",
                entrenador, socio.gimnasioId());
        UUID rutina = UUID.randomUUID();
        jdbc.update("INSERT INTO rutinas (id, gimnasio_id, socio_id, entrenador_id, nombre) VALUES (?, ?, ?, ?, ?)",
                rutina, socio.gimnasioId(), socio.id(), entrenador, nombre);
        Arrays.stream(ids).forEach(ejercicio -> jdbc.update(
                "INSERT INTO detalle_rutinas (gimnasio_id, rutina_id, ejercicio_id, series, repeticiones, tipo_ejercicio) "
                        + "VALUES (?, ?, ?, ?, 10, 'Fuerza')", socio.gimnasioId(), rutina, ejercicio, series));
        return rutina;
    }

    // --- Envíos ---

    /** Una serie tal como la manda el celular; se cambia con {@link #con}. */
    protected Map<String, Object> serie(UUID id, Long ejercicio, int numero, String peso, int repeticiones, int revision) {
        Map<String, Object> serie = new LinkedHashMap<>();
        serie.put("id", id);
        serie.put("ejercicioId", ejercicio);
        serie.put("numero", numero);
        serie.put("pesoKg", new BigDecimal(peso));
        serie.put("repeticiones", repeticiones);
        serie.put("realizadaEn", FechaNegocio.instante());
        serie.put("revision", revision);
        serie.put("eliminada", false);
        return serie;
    }

    protected Map<String, Object> con(Map<String, Object> serie, String campo, Object valor) {
        Map<String, Object> copia = new LinkedHashMap<>(serie);
        copia.put(campo, valor);
        return copia;
    }

    protected Map<String, Object> sesion(UUID id, UUID rutina, Instant iniciada, List<Map<String, Object>> series) {
        Map<String, Object> sesion = new LinkedHashMap<>();
        sesion.put("id", id);
        sesion.put("rutinaId", rutina);
        sesion.put("iniciadaEn", iniciada);
        sesion.put("series", series);
        return sesion;
    }

    @SafeVarargs
    protected final Map<String, Object> envio(Cuenta socio, Map<String, Object>... sesiones) {
        Map<String, Object> envio = new LinkedHashMap<>();
        envio.put("socioId", socio.id());
        envio.put("enviadoEn", FechaNegocio.instante());
        envio.put("sesiones", List.of(sesiones));
        return envio;
    }

    /** Lo más común: una sesión que empieza ahora, con esas series. */
    @SafeVarargs
    protected final Map<String, Object> envio(Cuenta socio, UUID sesion, UUID rutina, Map<String, Object>... series) {
        return envio(socio, sesion(sesion, rutina, FechaNegocio.instante(), List.of(series)));
    }

    protected ResultActions enviar(Cuenta cuenta, Object cuerpo) throws Exception {
        return mvc.perform(post("/api/entrenamientos/sincronizar")
                .header("Authorization", cuenta.autorizacion())
                .header("Accept", "application/json, application/problem+json")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo instanceof String texto ? texto : json.writeValueAsString(cuerpo)));
    }

    protected JsonNode sincronizar(Cuenta cuenta, Object cuerpo) throws Exception {
        return json.readTree(enviar(cuenta, cuerpo).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    protected JsonNode leer(Cuenta cuenta, String ruta) throws Exception {
        return json.readTree(mvc.perform(get("/api/entrenamientos" + ruta).header("Authorization", cuenta.autorizacion()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    /** Los estados de la respuesta, en el orden en que se enviaron las series. */
    protected List<String> estados(JsonNode respuesta) {
        List<String> estados = new ArrayList<>();
        respuesta.get("series").forEach(serie -> estados.add(serie.get("estado").asString()));
        return estados;
    }

    protected int filas(String tabla, Cuenta socio) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + tabla + " WHERE socio_id = ?", Integer.class, socio.id());
    }

    /** Lo que hay de verdad en la base: "peso x reps r revisión", con un * si está borrada. */
    protected String enBase(UUID serie) {
        return jdbc.queryForObject("SELECT peso_kg || ' x ' || repeticiones || ' r' || revision "
                + "|| CASE WHEN eliminada THEN ' *' ELSE '' END FROM series_entrenamiento WHERE id = ?", String.class, serie);
    }
}
