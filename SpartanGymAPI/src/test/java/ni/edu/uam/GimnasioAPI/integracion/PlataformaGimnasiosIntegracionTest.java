package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/** Lo que la plataforma ve y puede hacer con los gimnasios: cifras y suspender, nunca sus datos. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class PlataformaGimnasiosIntegracionTest extends IntegracionPostgresBase {

    private static final String CLAVE = "ClaveDePrueba123!";
    private static final String PROBLEMA = "application/json, application/problem+json";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private GimnasioRepository gimnasioRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private JwtService jwtService;
    @Autowired private MembresiaSocioRepository membresiaSocioRepository;
    @Autowired private PlatformTransactionManager transacciones;
    @Autowired private WebApplicationContext contexto;
    @MockitoBean private NotificacionService notificacionService;

    private MockMvc mvc;
    private String plataforma;

    @BeforeEach
    void preparar() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
        plataforma = tokenPlataforma();
    }

    @Test
    void cadaGimnasioTraeSusPropiasCifras() throws Exception {
        LocalDate hoy = FechaNegocio.hoy();
        UUID gimnasioA = crearGimnasio();
        UUID gimnasioB = crearGimnasio();
        sucursal(gimnasioA);
        sucursal(gimnasioA);
        sucursal(gimnasioB);
        membresia(gimnasioA, socio(gimnasioA, "Activo", true), hoy, "Activa");
        membresia(gimnasioA, socio(gimnasioA, null, true), hoy.plusDays(20), "Activa");
        membresia(gimnasioA, socio(gimnasioA, "Suspendido", true), hoy.plusDays(20), "Activa");
        membresia(gimnasioA, socio(gimnasioA, "Activo", true), hoy.minusDays(1), "Activa");
        membresia(gimnasioA, socio(gimnasioA, "Activo", false), hoy.plusDays(20), "Activa");
        membresia(gimnasioA, socio(gimnasioA, "Activo", true), hoy.minusDays(1), "Vencida");
        membresia(gimnasioB, socio(gimnasioB, "Activo", true), hoy.plusDays(5), "Activa");

        JsonNode a = deLaLista(gimnasioA);
        JsonNode b = deLaLista(gimnasioB);

        assertThat(a.get("sucursales").asInt()).isEqualTo(2);
        assertThat(a.get("sociosRegistrados").asInt()).isEqualTo(6);
        assertThat(a.get("sociosConAccesoHoy").asInt()).isEqualTo(2);
        assertThat(b.get("sucursales").asInt()).isEqualTo(1);
        assertThat(b.get("sociosRegistrados").asInt()).isEqualTo(1);
        assertThat(b.get("sociosConAccesoHoy").asInt()).isEqualTo(1);
        // La misma regla que ve el dueño en su inicio y que aplica la entrada con QR.
        TenantContext.setTenant(gimnasioA);
        assertThat(membresiaSocioRepository.contarSociosConAcceso(hoy)).isEqualTo(2);
    }

    @Test
    void laUltimaActividadEsElPagoConfirmadoOLaAsistenciaMasReciente() throws Exception {
        UUID conPago = crearGimnasio();
        UUID conAsistencia = crearGimnasio();
        UUID sinNada = crearGimnasio();
        LocalDateTime base = LocalDateTime.of(2026, 11, 3, 10, 30);
        UUID socioA = socio(conPago, "Activo", true);
        pago(conPago, socioA, base.plusHours(2), "Confirmado");
        asistencia(conPago, socioA, base);
        // Un pago sin confirmar todavía no es actividad.
        pago(conPago, socioA, base.plusDays(9), "Pendiente");
        UUID socioB = socio(conAsistencia, "Activo", true);
        pago(conAsistencia, socioB, base, "Confirmado");
        asistencia(conAsistencia, socioB, base.plusDays(1));

        assertThat(ultimaActividad(conPago)).isEqualTo(instante(base.plusHours(2)));
        assertThat(ultimaActividad(conAsistencia)).isEqualTo(instante(base.plusDays(1)));
        assertThat(deLaLista(sinNada).get("ultimaActividad").isNull()).isTrue();
    }

    @Test
    void laListaTraeASusAdministradoresPeroANadieMasNiALaPlataforma() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta admin = crearCuenta(gimnasio, "ROLE_ADMIN");
        Cuenta recepcion = crearCuenta(gimnasio, "ROLE_RECEPCIONISTA");
        String marca = "Zz" + UUID.randomUUID().toString().substring(0, 8);
        UUID socio = socio(gimnasio, "Activo", true);
        jdbc.update("UPDATE socios SET nombres = ?, telefono = '88887777', cedula = ? WHERE usuario_id = ?",
                marca, "C" + marca, socio);

        String cuerpo = lista();

        assertThat(deLaLista(gimnasio).propertyNames()).containsExactlyInAnyOrder("id", "nombre", "slug", "moneda", "activo",
                "fechaAlta", "sucursales", "sociosRegistrados", "sociosConAccesoHoy", "ultimaActividad",
                "suspendidoManual", "suscripcion", "plan", "planId", "numero", "administradores");
        // Con ellos se trata: así se busca a un cliente por quien llama.
        JsonNode administradores = deLaLista(gimnasio).get("administradores");
        assertThat(administradores).hasSize(1);
        assertThat(administradores.get(0).get("correo").asString()).isEqualTo(admin.correo());
        assertThat(deLaLista(gimnasio).get("numero").asInt()).isGreaterThan(1000);
        // De la suscripción, solo lo que se cobra al gimnasio.
        assertThat(deLaLista(gimnasio).get("suscripcion").propertyNames()).containsExactlyInAnyOrder("estado", "enPrueba",
                "proximoCobro", "diasRestantes", "total", "monedaCobro", "porDarDeBaja");
        assertThat(cuerpo).doesNotContain(marca, "88887777", recepcion.correo(), Gimnasio.PLATAFORMA_ID.toString());
    }

    @Test
    void suspendidoNadieEntraYLasSesionesAbiertasNoRevivenAlReactivar() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta admin = crearCuenta(gimnasio, "ROLE_ADMIN", passwordEncoder.encode(CLAVE));
        Cuenta otro = crearCuenta(crearGimnasio(), "ROLE_ADMIN");
        personal(admin).andExpect(status().isOk());

        cambiarEstado(plataforma, gimnasio, "false").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(gimnasio.toString()))
                .andExpect(jsonPath("$.activo").value(false));

        entrar(gimnasio, admin).andExpect(status().isForbidden());
        personal(admin).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("GIMNASIO_NO_DISPONIBLE"));
        personal(otro).andExpect(status().isOk());
        assertThat(deLaLista(gimnasio).get("activo").asBoolean()).isFalse();

        cambiarEstado(plataforma, gimnasio, "true").andExpect(status().isOk());

        entrar(gimnasio, admin).andExpect(status().isOk());
        personal(admin).andExpect(status().isUnauthorized());
    }

    @Test
    void reactivarUnoQueYaEstabaActivoNoCierraSesiones() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta admin = crearCuenta(gimnasio, "ROLE_ADMIN");

        cambiarEstado(plataforma, gimnasio, "true").andExpect(status().isOk());

        personal(admin).andExpect(status().isOk());
    }

    @Test
    void cambiarElNombreALaVezNoReactivaUnGimnasioSuspendido() {
        UUID gimnasio = crearGimnasio();
        TransactionTemplate enOtra = new TransactionTemplate(transacciones);
        enOtra.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
            Gimnasio leido = gimnasioRepository.findById(gimnasio).orElseThrow();
            enOtra.executeWithoutResult(e -> jdbc.update("UPDATE gimnasios SET activo = FALSE WHERE id = ?", gimnasio));
            leido.setNombreComercial("Renombrado " + gimnasio);
            gimnasioRepository.saveAndFlush(leido);
        });

        assertThat(jdbc.queryForObject("SELECT activo FROM gimnasios WHERE id = ?", Boolean.class, gimnasio)).isFalse();
    }

    @Test
    void guardarOtroDatoDeLaCuentaALaVezNoDeshaceElCierreDeSesiones() {
        UUID gimnasio = crearGimnasio();
        UUID admin = crearCuenta(gimnasio, "ROLE_ADMIN").id();
        TransactionTemplate enOtra = new TransactionTemplate(transacciones);
        enOtra.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        TenantContext.setTenant(gimnasio);

        new TransactionTemplate(transacciones).executeWithoutResult(estado -> {
            Usuario leido = usuarioRepository.findById(admin).orElseThrow();
            enOtra.executeWithoutResult(e -> jdbc.update("UPDATE usuarios SET auth_version = auth_version + 1 WHERE id = ?", admin));
            leido.setFotoUrl("/imagenes/nueva.webp");
            usuarioRepository.saveAndFlush(leido);
        });

        assertThat(jdbc.queryForObject("SELECT auth_version FROM usuarios WHERE id = ?", Integer.class, admin)).isEqualTo(1);
    }

    @Test
    void quienEstabaEntrandoMientrasSeSuspendiaTampocoReviveAlReactivar() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta admin = crearCuenta(gimnasio, "ROLE_ADMIN");
        cambiarEstado(plataforma, gimnasio, "false").andExpect(status().isOk());
        // Un login que ya había pasado el filtro termina después de la suspensión y sale con la versión nueva.
        TenantContext.setTenant(gimnasio);
        String tardio = "Bearer " + jwtService.generateToken(new UserDetailsImpl(usuarioRepository.findById(admin.id()).orElseThrow()));

        cambiarEstado(plataforma, gimnasio, "true").andExpect(status().isOk());

        mvc.perform(get("/api/personal").header("Authorization", tardio)).andExpect(status().isUnauthorized());
    }

    @Test
    void nadieSuspendeLaPlataforma() throws Exception {
        cambiarEstado(plataforma, Gimnasio.PLATAFORMA_ID, "false").andExpect(status().isNotFound());
        cambiarEstado(plataforma, UUID.randomUUID(), "false").andExpect(status().isNotFound());

        assertThat(jdbc.queryForObject("SELECT activo FROM gimnasios WHERE id = ?", Boolean.class, Gimnasio.PLATAFORMA_ID)).isTrue();
    }

    @Test
    void superadminPuedeCambiarLaMonedaDelGimnasioSinConvertirPagosExistentes() throws Exception {
        UUID gimnasio = crearGimnasio();
        UUID socio = socio(gimnasio, "Activo", true);
        pago(gimnasio, socio, LocalDateTime.now(), "Confirmado");

        mvc.perform(put("/api/plataforma/gimnasios/{id}/moneda", gimnasio)
                        .header("Authorization", plataforma)
                        .header("Accept", PROBLEMA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"moneda\":\"USD\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.moneda").value("USD"));

        assertThat(jdbc.queryForObject("SELECT moneda FROM gimnasios WHERE id = ?", String.class, gimnasio)).isEqualTo("USD");
        assertThat(deLaLista(gimnasio).get("moneda").asString()).isEqualTo("USD");
    }

    @Test
    void sinDecirElEstadoSeRechaza() throws Exception {
        cambiarEstado(plataforma, crearGimnasio(), "null").andExpect(status().isBadRequest());
    }

    @Test
    void soloEntraQuienAdministraLaPlataforma() throws Exception {
        UUID gimnasio = crearGimnasio();
        for (String rol : new String[] {"ROLE_ADMIN", "ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR", "ROLE_SOCIO"}) {
            String token = crearCuenta(gimnasio, rol).token();
            mvc.perform(get("/api/plataforma/gimnasios").header("Authorization", token)).andExpect(status().isForbidden());
            cambiarEstado(token, gimnasio, "false").andExpect(status().isForbidden());
            cambiarMoneda(token, gimnasio, "USD").andExpect(status().isForbidden());
            // También lo que todavía no existe: la regla cubre toda la ruta, no cada método.
            mvc.perform(get("/api/plataforma/lo-que-venga").header("Authorization", token)).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/plataforma/gimnasios")).andExpect(status().isUnauthorized());
        assertThat(jdbc.queryForObject("SELECT activo FROM gimnasios WHERE id = ?", Boolean.class, gimnasio)).isTrue();
    }

    private String lista() throws Exception {
        return mvc.perform(get("/api/plataforma/gimnasios").header("Authorization", plataforma))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private JsonNode deLaLista(UUID gimnasio) throws Exception {
        for (JsonNode fila : objectMapper.readTree(lista())) {
            if (gimnasio.toString().equals(fila.get("id").asString())) {
                return fila;
            }
        }
        throw new AssertionError("El gimnasio no está en la lista");
    }

    private Instant ultimaActividad(UUID gimnasio) throws Exception {
        return Instant.parse(deLaLista(gimnasio).get("ultimaActividad").asString());
    }

    private static Instant instante(LocalDateTime hora) {
        return hora.atZone(ZoneId.systemDefault()).toInstant();
    }

    private ResultActions cambiarEstado(String token, UUID gimnasio, String activo) throws Exception {
        return mvc.perform(patch("/api/plataforma/gimnasios/{id}/estado", gimnasio).header("Authorization", token)
                .header("Accept", PROBLEMA).contentType(MediaType.APPLICATION_JSON).content("{\"activo\":" + activo + "}"));
    }

    private ResultActions cambiarMoneda(String token, UUID gimnasio, String moneda) throws Exception {
        return mvc.perform(put("/api/plataforma/gimnasios/{id}/moneda", gimnasio).header("Authorization", token)
                .header("Accept", PROBLEMA).contentType(MediaType.APPLICATION_JSON)
                .content("{\"moneda\":\"" + moneda + "\"}"));
    }

    private ResultActions personal(Cuenta cuenta) throws Exception {
        return mvc.perform(get("/api/personal").header("Authorization", cuenta.token()).header("Accept", PROBLEMA));
    }

    private ResultActions entrar(UUID gimnasio, Cuenta cuenta) throws Exception {
        return mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\",\"gimnasioSlug\":\"gym-%s\"}"
                        .formatted(cuenta.correo(), CLAVE, gimnasio)));
    }

    private void sucursal(UUID gimnasio) {
        jdbc.update("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, ?, 'Managua', 50, '06:00', '22:00')", gimnasio, "Sucursal " + UUID.randomUUID());
    }

    private UUID socio(UUID gimnasio, String estadoAcceso, boolean cuentaActiva) {
        UUID id = crearCuenta(gimnasio, "ROLE_SOCIO").id();
        jdbc.update("UPDATE usuarios SET activo = ? WHERE id = ?", cuentaActiva, id);
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, estado_acceso) VALUES (?, ?, 'Socio', 'Prueba', ?)",
                id, gimnasio, estadoAcceso);
        return id;
    }

    private UUID pago(UUID gimnasio, UUID socio, LocalDateTime cuando, String estado) {
        return jdbc.queryForObject("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago, estado, fecha_transaccion) "
                + "VALUES (?, ?, 25, 'Efectivo', ?, ?) RETURNING id", UUID.class, gimnasio, socio, estado, cuando);
    }

    private void asistencia(UUID gimnasio, UUID socio, LocalDateTime cuando) {
        jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora, estado_acceso) VALUES (?, ?, ?, 'Permitido')",
                gimnasio, socio, cuando);
    }

    private void membresia(UUID gimnasio, UUID socio, LocalDate vence, String estado) {
        Integer tipo = jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, ?, 30, 25) RETURNING id", Integer.class, gimnasio, "Plan " + UUID.randomUUID());
        jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                gimnasio, socio, tipo, pago(gimnasio, socio, LocalDateTime.now(), "Confirmado"), vence.minusDays(30), vence, estado);
    }
}
