package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.services.NotificacionService;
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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/**
 * Dar o devolver el acceso a un administrador con un enlace de un solo uso. En producción no sale
 * correo: ese enlace, enviado por WhatsApp, es lo único que tiene el dueño para entrar.
 */
@ExtendWith(OutputCaptureExtension.class)
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class EnlaceAccesoIntegracionTest extends IntegracionPostgresBase {

    private static final String CLAVE = "ClaveDePrueba123!";
    private static final String CLAVE_NUEVA = "LaEligioElDueno456!";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private WebApplicationContext contexto;
    @MockitoBean private NotificacionService notificacionService;

    private MockMvc mvc;
    private Cuenta plataforma;
    private UUID gimnasio;
    private Cuenta admin;
    private String ip;

    @BeforeEach
    void preparar() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
        plataforma = crearCuenta(ni.edu.uam.GimnasioAPI.models.Gimnasio.PLATAFORMA_ID, "ROLE_SUPERADMIN");
        gimnasio = crearGimnasio();
        admin = crearCuenta(gimnasio, "ROLE_ADMIN", passwordEncoder.encode(CLAVE));
        // Los límites por IP se guardan en la base: cada prueba usa la suya.
        ip = "ip-" + UUID.randomUUID();
    }

    @Test
    void elEnlaceSirveUnaSolaVezYElDuenoEligeSuContrasena() throws Exception {
        jdbc.update("UPDATE usuarios SET debe_cambiar_password = TRUE WHERE id = ?", admin.id());
        JsonNode enlace = enlacePara(admin);

        assertThat(Duration.between(Instant.now(), Instant.parse(enlace.get("vence").asString())))
                .isBetween(Duration.ofHours(23).plusMinutes(58), Duration.ofHours(24));
        assertThat(enlace.get("enlace").asString()).contains("&gimnasio=gym-" + gimnasio);
        usar(gimnasio, enlace).andExpect(status().isOk());

        entrar(gimnasio, admin.correo(), CLAVE_NUEVA).andExpect(status().isOk())
                .andExpect(jsonPath("$.debeCambiarPassword").value(org.hamcrest.Matchers.not(true)));
        entrar(gimnasio, admin.correo(), CLAVE).andExpect(status().isBadRequest());
        usar(gimnasio, enlace).andExpect(status().isBadRequest());
    }

    @Test
    void generarOtroAnulaElAnterior() throws Exception {
        JsonNode primero = enlacePara(admin);
        JsonNode segundo = enlacePara(admin);

        usar(gimnasio, primero).andExpect(status().isBadRequest());
        usar(gimnasio, segundo).andExpect(status().isOk());
    }

    @Test
    void olvideMiContrasenaNoAnulaElEnlaceDeAcceso() throws Exception {
        JsonNode enlace = enlacePara(admin);

        // Es público: lo puede pedir cualquiera que sepa el correo del dueño.
        mvc.perform(post("/api/auth/forgot-password").header("X-Gimnasio-Slug", "gym-" + gimnasio)
                        .header("X-Forwarded-For", ip).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + admin.correo() + "\"}"))
                .andExpect(status().isOk());
        verify(notificacionService).enviarCorreoRecuperacionPassword(any(), contains(admin.correo()), anyString(), anyString(), anyLong());

        usar(gimnasio, enlace).andExpect(status().isOk());
    }

    @Test
    void usarElEnlaceDeAccesoAnulaElDeOlvideMiContrasena() throws Exception {
        JsonNode enlace = enlacePara(admin);
        mvc.perform(post("/api/auth/forgot-password").header("X-Gimnasio-Slug", "gym-" + gimnasio)
                .header("X-Forwarded-For", ip).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + admin.correo() + "\"}"));

        usar(gimnasio, enlace).andExpect(status().isOk());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM password_reset_tokens WHERE usuario_id = ? AND NOT usado",
                Integer.class, admin.id())).isZero();
    }

    @Test
    void suspenderAnulaLosEnlacesPendientes() throws Exception {
        JsonNode enlace = enlacePara(admin);

        suspender(false);
        usar(gimnasio, enlace).andExpect(status().isForbidden());
        suspender(true);

        usar(gimnasio, enlace).andExpect(status().isBadRequest());
        usar(gimnasio, enlacePara(admin)).andExpect(status().isOk());
    }

    @Test
    void generarloCierraLasSesionesDeEseAdministradorYDeNadieMas() throws Exception {
        Cuenta otroAdmin = crearCuenta(gimnasio, "ROLE_ADMIN");
        personal(admin).andExpect(status().isOk());

        enlacePara(admin);

        personal(admin).andExpect(status().isUnauthorized());
        personal(otroAdmin).andExpect(status().isOk());
    }

    @Test
    void quedaRegistradoQuienLoGeneroSinElEnlace() throws Exception {
        JsonNode enlace = enlacePara(admin);
        String token = token(enlace);

        List<Map<String, Object>> filas = registros(gimnasio);

        assertThat(filas).hasSize(1);
        Map<String, Object> fila = filas.get(0);
        assertThat(fila.get("administrador_id")).isEqualTo(admin.id());
        assertThat(fila.get("administrador_correo")).isEqualTo(admin.correo());
        assertThat(fila.get("generado_por")).isEqualTo(plataforma.id());
        assertThat(fila.get("generado_por_correo")).isEqualTo(plataforma.correo());
        assertThat(((java.sql.Timestamp) fila.get("generado_en")).toInstant())
                .isBetween(Instant.now().minusSeconds(60), Instant.now().plusSeconds(1));
        assertThat(((java.sql.Timestamp) fila.get("vence_en")).toInstant())
                .isEqualTo(Instant.parse(enlace.get("vence").asString()));
        assertThat(fila.toString()).doesNotContain(token, huella(token));
    }

    @Test
    void vencidoNoSirve() throws Exception {
        JsonNode enlace = enlacePara(admin);
        jdbc.update("UPDATE password_reset_tokens SET fecha_expiracion = fecha_expiracion - INTERVAL '25 hours' WHERE usuario_id = ?",
                admin.id());

        usar(gimnasio, enlace).andExpect(status().isBadRequest());
    }

    @Test
    void conElGimnasioSuspendidoPrimeroHayQueReactivarlo() throws Exception {
        suspender(false);

        pedirEnlace(gimnasio, admin.id()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Reactiva el gimnasio antes de generar el enlace."));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM password_reset_tokens WHERE usuario_id = ?",
                Integer.class, admin.id())).isZero();
        assertThat(registros(gimnasio)).isEmpty();
    }

    @Test
    void soloParaAdministradoresActivosDeEseGimnasio() throws Exception {
        Cuenta inactivo = crearCuenta(gimnasio, "ROLE_ADMIN");
        jdbc.update("UPDATE usuarios SET activo = FALSE WHERE id = ?", inactivo.id());
        List<UUID> ajenos = List.of(
                crearCuenta(gimnasio, "ROLE_SOCIO").id(),
                crearCuenta(gimnasio, "ROLE_RECEPCIONISTA").id(),
                crearCuenta(gimnasio, "ROLE_SUPERADMIN").id(),
                crearCuenta(crearGimnasio(), "ROLE_ADMIN").id(),
                inactivo.id(), plataforma.id(), UUID.randomUUID());

        for (UUID ajeno : ajenos) {
            pedirEnlace(gimnasio, ajeno).andExpect(status().isNotFound());
        }
        pedirEnlace(UUID.randomUUID(), admin.id()).andExpect(status().isNotFound());
        pedirEnlace(ni.edu.uam.GimnasioAPI.models.Gimnasio.PLATAFORMA_ID, plataforma.id()).andExpect(status().isNotFound());
    }

    @Test
    void losAdministradoresSeVenSoloParaElegirAQuienDevolverleElAcceso() throws Exception {
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Ana', 'Pérez')",
                admin.id(), gimnasio);
        Cuenta sinFicha = crearCuenta(gimnasio, "ROLE_ADMIN");
        Cuenta inactivo = crearCuenta(gimnasio, "ROLE_ADMIN");
        jdbc.update("UPDATE usuarios SET activo = FALSE WHERE id = ?", inactivo.id());
        crearCuenta(gimnasio, "ROLE_RECEPCIONISTA");
        crearCuenta(crearGimnasio(), "ROLE_ADMIN");

        JsonNode lista = objectMapper.readTree(administradores(gimnasio).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));

        assertThat(lista).hasSize(2);
        assertThat(lista).anySatisfy(fila -> {
            assertThat(fila.propertyNames()).containsExactlyInAnyOrder("id", "nombre", "correo");
            assertThat(fila.get("id").asString()).isEqualTo(admin.id().toString());
            assertThat(fila.get("nombre").asString()).isEqualTo("Ana Pérez");
            assertThat(fila.get("correo").asString()).isEqualTo(admin.correo());
        });
        // Una cuenta sin ficha de personal también se puede elegir.
        assertThat(lista).anySatisfy(fila -> assertThat(fila.get("nombre").asString()).isEqualTo(sinFicha.correo()));
        administradores(UUID.randomUUID()).andExpect(status().isNotFound());
        administradores(ni.edu.uam.GimnasioAPI.models.Gimnasio.PLATAFORMA_ID).andExpect(status().isNotFound());
    }

    @Test
    void elEnlaceNoSaleEnElLogNiElCorreoDeLaPlataforma(CapturedOutput salida) throws Exception {
        String token = token(enlacePara(admin));
        suspender(false);

        assertThat(salida.getAll()).contains("Enlace de acceso").doesNotContain(token, huella(token), plataforma.correo());
    }

    @Test
    void registrarUnGimnasioDevuelveElEnlaceYNoPideContrasena(CapturedOutput salida) throws Exception {
        String sufijo = UUID.randomUUID().toString().replace("-", "");
        String correo = "dueno-" + sufijo + "@integracion.test";

        JsonNode creado = objectMapper.readTree(registrar(sufijo, correo).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        UUID nuevo = UUID.fromString(creado.get("gimnasioId").asString());

        // Nace con una contraseña que nadie conoce: hasta usar el enlace no se puede entrar.
        assertThat(jdbc.queryForObject("SELECT debe_cambiar_password FROM usuarios WHERE email = ?", Boolean.class, correo)).isFalse();
        assertThat(registros(nuevo)).hasSize(1);
        assertThat(registros(nuevo).get(0).get("generado_por")).isEqualTo(plataforma.id());
        String token = tokenDe(creado.get("enlaceAcceso").asString());
        assertThat(creado.get("enlaceVence").asString()).isNotBlank();
        assertThat(salida.getAll()).doesNotContain(token);
        // En producción no sale correo: nada puede depender de que llegue uno.
        verifyNoInteractions(notificacionService);

        restablecer("alta-" + sufijo, token).andExpect(status().isOk());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\",\"gimnasioSlug\":\"alta-%s\"}".formatted(correo, CLAVE_NUEVA, sufijo)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("ROLE_ADMIN"));
    }

    @Test
    void registrarConDatosRepetidosDiceCualYNoDejaNadaAMedias() throws Exception {
        String sufijo = UUID.randomUUID().toString().replace("-", "");

        registrar(sufijo, admin.correo()).andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("El correo del administrador ya está en uso."));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM gimnasios WHERE slug = ?", Integer.class, "alta-" + sufijo)).isZero();

        registrar(sufijo, "a-" + sufijo + "@integracion.test").andExpect(status().isCreated());
        registrar(sufijo, "b-" + sufijo + "@integracion.test").andExpect(status().isConflict());
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuarios WHERE email = ?", Integer.class,
                "b-" + sufijo + "@integracion.test")).isZero();
    }

    private ResultActions registrar(String sufijo, String correo) throws Exception {
        return mvc.perform(post("/api/plataforma/gimnasios").header("Authorization", plataforma.token())
                .header("Accept", "application/json, application/problem+json")
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"nombreComercial":"Alta %1$s","correo":"contacto@integracion.test","telefono":"88880000","slug":"alta-%1$s",
                         "administrador":{"nombres":"Ana","apellidos":"Dueña","correo":"%2$s"},
                         "sucursalPrincipal":{"nombre":"Principal","ubicacion":"Managua","capacidad":50,
                                              "horarioApertura":"06:00","horarioCierre":"22:00"}}
                        """.formatted(sufijo, correo)));
    }

    private JsonNode enlacePara(Cuenta cuenta) throws Exception {
        return objectMapper.readTree(pedirEnlace(gimnasio, cuenta.id()).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private ResultActions pedirEnlace(UUID gimnasioId, UUID usuarioId) throws Exception {
        return mvc.perform(post("/api/plataforma/gimnasios/{g}/administradores/{u}/enlace-acceso", gimnasioId, usuarioId)
                .header("Authorization", plataforma.token()).header("Accept", "application/json, application/problem+json"));
    }

    private ResultActions administradores(UUID gimnasioId) throws Exception {
        return mvc.perform(get("/api/plataforma/gimnasios/{g}/administradores", gimnasioId)
                .header("Authorization", plataforma.token()));
    }

    private void suspender(boolean activo) throws Exception {
        mvc.perform(patch("/api/plataforma/gimnasios/{id}/estado", gimnasio).header("Authorization", plataforma.token())
                .contentType(MediaType.APPLICATION_JSON).content("{\"activo\":" + activo + "}")).andExpect(status().isOk());
    }

    private ResultActions usar(UUID gimnasioId, JsonNode enlace) throws Exception {
        return restablecer("gym-" + gimnasioId, token(enlace));
    }

    private ResultActions restablecer(String slug, String token) throws Exception {
        return mvc.perform(post("/api/auth/reset-password").header("X-Gimnasio-Slug", slug).header("X-Forwarded-For", ip)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"token\":\"%s\",\"password\":\"%s\"}".formatted(token, CLAVE_NUEVA)));
    }

    private ResultActions entrar(UUID gimnasioId, String correo, String password) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\",\"gimnasioSlug\":\"gym-%s\"}".formatted(correo, password, gimnasioId)));
    }

    private ResultActions personal(Cuenta cuenta) throws Exception {
        return mvc.perform(get("/api/personal").header("Authorization", cuenta.token()));
    }

    private List<Map<String, Object>> registros(UUID gimnasioId) {
        return jdbc.queryForList("SELECT * FROM enlaces_acceso_generados WHERE gimnasio_id = ?", gimnasioId);
    }

    private static String token(JsonNode enlace) {
        return tokenDe(enlace.get("enlace").asString());
    }

    private static String tokenDe(String enlace) {
        return enlace.replaceAll(".*[?&]token=([^&]+).*", "$1");
    }

    private static String huella(String token) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
    }
}
