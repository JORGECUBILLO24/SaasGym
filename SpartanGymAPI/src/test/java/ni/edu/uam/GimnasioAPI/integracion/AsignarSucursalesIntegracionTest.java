package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.context.WebApplicationContext;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/** Administración completa la sucursal de socios y personal. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class AsignarSucursalesIntegracionTest extends IntegracionPostgresBase {

    private static final String CLAVE = "ClaveInicial123!";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private WebApplicationContext contexto;

    private MockMvc mvc;
    private UUID central;
    private UUID norte;
    private Cuenta admin;
    private final List<UUID> sociosCreados = new ArrayList<>();

    @BeforeEach
    void preparar() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
        central = sucursal(gimnasioPruebasId);
        norte = sucursal(gimnasioPruebasId);
        admin = crearCuenta(gimnasioPruebasId, "ROLE_ADMIN", passwordEncoder.encode(CLAVE));
    }

    /** La base es compartida y los reportes cuentan entradas y pagos del gimnasio: se quitan los de aquí. */
    @AfterEach
    void borrarMovimientos() {
        for (UUID socio : sociosCreados) {
            jdbc.update("DELETE FROM asistencias WHERE socio_id = ?", socio);
            jdbc.update("DELETE FROM membresias_socio WHERE socio_id = ?", socio);
            jdbc.update("DELETE FROM pagos WHERE socio_id = ?", socio);
        }
    }

    // ---- Socios ----

    @Test
    void elAdministradorAsignaLaSucursalYSeConservaElHistorial() throws Exception {
        Cuenta socio = socio(null);
        Cuenta entrenador = personal("ROLE_ENTRENADOR", null);
        int plan = jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, ?, 30, 700) RETURNING id", Integer.class, gimnasioPruebasId, "Plan " + UUID.randomUUID());
        UUID pago = jdbc.queryForObject("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago) "
                + "VALUES (?, ?, 700, 'Efectivo') RETURNING id", UUID.class, gimnasioPruebasId, socio.id());
        jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, CURRENT_DATE, CURRENT_DATE + 30, 'Activa')", gimnasioPruebasId, socio.id(), plan, pago);
        jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id) VALUES (?, ?)", gimnasioPruebasId, socio.id());
        jdbc.update("INSERT INTO rutinas (gimnasio_id, socio_id, entrenador_id, nombre) VALUES (?, ?, ?, 'Fuerza')",
                gimnasioPruebasId, socio.id(), entrenador.id());

        Respuesta alta = cambiarSucursal(admin, socio.id(), central, false);

        assertThat(alta.codigo()).as(alta.cuerpo()).isEqualTo(200);
        assertThat(alta.cuerpo()).contains("\"sucursalId\":\"" + central + "\"");
        assertThat(sucursalDe(socio)).isEqualTo(central);
        assertThat(cambiarSucursal(admin, socio.id(), norte, false).codigo()).isEqualTo(200);
        assertThat(sucursalDe(socio)).isEqualTo(norte);
        for (String tabla : new String[] {"pagos", "membresias_socio", "asistencias", "rutinas"}) {
            assertThat(cuantos("SELECT COUNT(*) FROM " + tabla + " WHERE socio_id = ?", socio.id())).as(tabla).isOne();
        }
        assertThat(cuantos("SELECT COUNT(*) FROM socio_cambios WHERE socio_id = ? AND campos = 'sucursal'", socio.id()))
                .isEqualTo(2);
    }

    @Test
    void soloElAdministradorCambiaLaSucursal() throws Exception {
        Cuenta socio = socio(central);

        for (String rol : new String[] {"ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR"}) {
            assertThat(cambiarSucursal(personal(rol, central), socio.id(), norte, false).codigo()).isEqualTo(403);
        }
        assertThat(cambiarSucursal(socio, socio.id(), norte, false).codigo()).isEqualTo(403);
        assertThat(sucursalDe(socio)).isEqualTo(central);
    }

    @Test
    void soloSucursalesYSociosDeSuGimnasio() throws Exception {
        UUID otroGimnasio = crearGimnasio();
        UUID ajena = sucursal(otroGimnasio);
        Cuenta socioAjeno = crearCuenta(otroGimnasio, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Socio', 'Ajeno')",
                socioAjeno.id(), otroGimnasio);
        Cuenta socio = socio(central);

        assertThat(cambiarSucursal(admin, socio.id(), ajena, false).codigo()).isEqualTo(404);
        assertThat(cambiarSucursal(admin, socioAjeno.id(), central, false).codigo()).isEqualTo(404);
        assertThat(cambiarSucursal(admin, socio.id(), null, false).codigo()).isEqualTo(400);
        assertThat(sucursalDe(socio)).isEqualTo(central);
    }

    @Test
    void conUnEntrenadorDeOtraSucursalNoCambiaNadaSinConfirmar() throws Exception {
        Cuenta socio = socio(central);
        Cuenta entrenador = personal("ROLE_ENTRENADOR", central);
        asignarEntrenador(socio, entrenador);
        UUID chat = conversacion(socio, entrenador);

        Respuesta sinConfirmar = cambiarSucursal(admin, socio.id(), norte, false);

        assertThat(sinConfirmar.codigo()).isEqualTo(409);
        assertThat(sinConfirmar.cuerpo()).contains("entrenador", "chat");
        assertThat(sucursalDe(socio)).isEqualTo(central);
        assertThat(entrenadorDe(socio)).isEqualTo(entrenador.id());
        assertThat(activa(chat)).isTrue();

        Respuesta confirmado = cambiarSucursal(admin, socio.id(), norte, true);

        assertThat(confirmado.codigo()).as(confirmado.cuerpo()).isEqualTo(200);
        assertThat(sucursalDe(socio)).isEqualTo(norte);
        assertThat(entrenadorDe(socio)).isNull();
        assertThat(activa(chat)).isFalse();
        assertThat(cuantos("SELECT COUNT(*) FROM conversaciones WHERE socio_id = ?", socio.id())).isOne();
    }

    @Test
    void unEntrenadorSinSucursalOQueYaEsDeLaNuevaSeQueda() throws Exception {
        Cuenta sinSucursal = socio(central);
        Cuenta libre = personal("ROLE_ENTRENADOR", null);
        asignarEntrenador(sinSucursal, libre);
        Cuenta deDestino = socio(null);
        Cuenta delNorte = personal("ROLE_ENTRENADOR", norte);
        asignarEntrenador(deDestino, delNorte);

        assertThat(cambiarSucursal(admin, sinSucursal.id(), norte, false).codigo()).isEqualTo(200);
        assertThat(cambiarSucursal(admin, deDestino.id(), norte, false).codigo()).isEqualTo(200);
        assertThat(entrenadorDe(sinSucursal)).isEqualTo(libre.id());
        assertThat(entrenadorDe(deDestino)).isEqualTo(delNorte.id());
    }

    // ---- Personal ----

    @Test
    void recepcionYEntrenadorSeCreanConSucursal() throws Exception {
        for (String rol : new String[] {"ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR"}) {
            Respuesta sin = registrarPersonal(rol, null);
            assertThat(sin.codigo()).isEqualTo(400);
            assertThat(sin.cuerpo()).contains("sucursal");
            assertThat(registrarPersonal(rol, central).codigo()).isEqualTo(200);
        }
        assertThat(registrarPersonal("ROLE_ADMIN", null).codigo()).isEqualTo(200);
    }

    @Test
    void aRecepcionYEntrenadorNoSeLesQuitaLaSucursal() throws Exception {
        Cuenta recepcion = personal("ROLE_RECEPCIONISTA", central);
        Cuenta otroAdmin = personal("ROLE_ADMIN", central);

        assertThat(sucursalDePersonal(recepcion, null).codigo()).isEqualTo(400);
        assertThat(sucursalDePersonal(recepcion, norte).codigo()).isEqualTo(200);
        assertThat(sucursalDePersonal(otroAdmin, null).codigo()).isEqualTo(200);
        // Sin sucursal no se le puede pasar a un rol que la necesita.
        assertThat(rolDe(otroAdmin, "ROLE_ENTRENADOR").codigo()).isEqualTo(400);
        assertThat(sucursalDePersonal(otroAdmin, central).codigo()).isEqualTo(200);
        assertThat(rolDe(otroAdmin, "ROLE_ENTRENADOR").codigo()).isEqualTo(200);
    }

    @Test
    void quienYaEstabaSinSucursalSigueIgualHastaQueLoAsignen() throws Exception {
        Cuenta antigua = personal("ROLE_RECEPCIONISTA", null);
        Cuenta socio = socio(norte);

        assertThat(enviar(get("/api/socios"), antigua.token()).cuerpo()).contains(socio.id().toString());
        assertThat(sucursalDePersonal(antigua, central).codigo()).isEqualTo(200);
    }

    // ---- Apoyos ----

    private record Respuesta(int codigo, String cuerpo) {}

    private Respuesta enviar(MockHttpServletRequestBuilder pedido, String token) throws Exception {
        var respuesta = mvc.perform(pedido.header("Authorization", token).header("X-Gimnasio-Slug", "spartan-gym"))
                .andReturn().getResponse();
        // La petición limpia el gimnasio al terminar; la prueba sigue necesitándolo.
        establecerGimnasioDePrueba();
        return new Respuesta(respuesta.getStatus(), respuesta.getContentAsString(StandardCharsets.UTF_8));
    }

    private Respuesta cambiarSucursal(Cuenta actor, UUID socio, UUID sucursal, boolean quitarEntrenador) throws Exception {
        return enviar(patch("/api/socios/{id}/sucursal", socio).contentType(MediaType.APPLICATION_JSON)
                .content("{\"sucursalId\":%s,\"quitarEntrenador\":%s}".formatted(json(sucursal), quitarEntrenador)),
                actor.token());
    }

    private Respuesta sucursalDePersonal(Cuenta persona, UUID sucursal) throws Exception {
        Respuesta respuesta = enviar(patch("/api/personal/{id}/sucursal", persona.id())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"sucursalId\":%s}".formatted(json(sucursal))), admin.token());
        return respuesta;
    }

    private Respuesta rolDe(Cuenta persona, String rol) throws Exception {
        return enviar(patch("/api/personal/{id}/rol", persona.id()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"rol\":\"%s\"}".formatted(rol)), admin.token());
    }

    private Respuesta registrarPersonal(String rol, UUID sucursal) throws Exception {
        return enviar(post("/api/personal/registrar").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"p-%s@integracion.test","password":"%s","nombres":"Ana","apellidos":"Prueba","rol":"%s","sucursalId":%s}
                """.formatted(UUID.randomUUID(), CLAVE, rol, json(sucursal))), admin.token());
    }

    private static String json(UUID id) {
        return id == null ? "null" : "\"" + id + "\"";
    }

    private UUID sucursal(UUID gimnasio) {
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO sucursales (id, gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre)
                VALUES (?, ?, ?, 'Dirección de prueba', 50, '06:00', '22:00')
                """, id, gimnasio, "Sede " + id);
        return id;
    }

    private Cuenta socio(UUID sucursal) {
        Cuenta cuenta = crearCuenta(gimnasioPruebasId, "ROLE_SOCIO", passwordEncoder.encode(CLAVE));
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Socio', 'Prueba', ?)",
                cuenta.id(), gimnasioPruebasId, sucursal);
        sociosCreados.add(cuenta.id());
        return cuenta;
    }

    private Cuenta personal(String rol, UUID sucursal) {
        Cuenta cuenta = crearCuenta(gimnasioPruebasId, rol, passwordEncoder.encode(CLAVE));
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Ana', 'Prueba', ?)",
                cuenta.id(), gimnasioPruebasId, sucursal);
        return cuenta;
    }

    private void asignarEntrenador(Cuenta socio, Cuenta entrenador) {
        jdbc.update("UPDATE socios SET entrenador_asignado_id = ? WHERE usuario_id = ?", entrenador.id(), socio.id());
    }

    private UUID conversacion(Cuenta socio, Cuenta entrenador) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO conversaciones (id, gimnasio_id, socio_id, entrenador_id, activa, creada_en) "
                + "VALUES (?, ?, ?, ?, TRUE, now())", id, gimnasioPruebasId, socio.id(), entrenador.id());
        return id;
    }

    private UUID sucursalDe(Cuenta socio) {
        return jdbc.queryForObject("SELECT sucursal_id FROM socios WHERE usuario_id = ?", UUID.class, socio.id());
    }

    private UUID entrenadorDe(Cuenta socio) {
        return jdbc.queryForObject("SELECT entrenador_asignado_id FROM socios WHERE usuario_id = ?", UUID.class, socio.id());
    }

    private boolean activa(UUID conversacion) {
        return jdbc.queryForObject("SELECT activa FROM conversaciones WHERE id = ?", Boolean.class, conversacion);
    }

    private int cuantos(String sql, UUID id) {
        return jdbc.queryForObject(sql, Integer.class, id);
    }
}
