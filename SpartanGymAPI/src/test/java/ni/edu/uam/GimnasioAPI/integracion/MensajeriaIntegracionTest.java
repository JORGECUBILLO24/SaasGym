package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.dto.RutinaDetalleRequest;
import ni.edu.uam.GimnasioAPI.dto.RutinaRequest;
import ni.edu.uam.GimnasioAPI.repositories.ConversacionRepository;
import ni.edu.uam.GimnasioAPI.repositories.MensajeConversacionRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.services.RutinaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/** El chat entre un socio y su entrenador: quién entra, qué se entrega y qué queda como leído. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class MensajeriaIntegracionTest extends IntegracionPostgresBase {

    private static final Instant BASE = Instant.parse("2026-11-03T16:00:00Z");

    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private RutinaService rutinaService;
    @Autowired private ConversacionRepository conversacionRepository;
    @Autowired private MensajeConversacionRepository mensajeRepository;
    @Autowired private WebApplicationContext contexto;
    @MockitoBean private NotificacionService notificacionService;

    private MockMvc mvc;
    private UUID gimnasio;
    private Cuenta entrenador;
    private Cuenta socio;
    private UUID chat;

    @BeforeEach
    void preparar() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
        gimnasio = crearGimnasio();
        entrenador = personal(gimnasio, "ROLE_ENTRENADOR");
        socio = socio(gimnasio, entrenador);
        chat = conversacion(gimnasio, socio, entrenador, true);
    }

    // --- Quién entra ---

    @Test
    void nadieLeeNiEscribeUnChatAjenoNiDeOtroGimnasio() throws Exception {
        UUID mensaje = mensaje(chat, entrenador, 0);
        UUID otroGimnasio = crearGimnasio();
        Cuenta otroEntrenador = personal(gimnasio, "ROLE_ENTRENADOR");
        Cuenta entrenadorDeFuera = personal(otroGimnasio, "ROLE_ENTRENADOR");
        List<Cuenta> ajenos = List.of(
                otroEntrenador, socio(gimnasio, entrenador), socio(gimnasio, otroEntrenador),
                personal(gimnasio, "ROLE_ADMIN"), personal(gimnasio, "ROLE_RECEPCIONISTA"),
                entrenadorDeFuera, socio(otroGimnasio, entrenadorDeFuera), personal(otroGimnasio, "ROLE_ADMIN"));

        for (Cuenta ajeno : ajenos) {
            assertThat(estado(leer(ajeno, chat, null))).isIn(403, 404);
            assertThat(estado(enviar(ajeno, chat, "intruso"))).isIn(403, 404);
            assertThat(estado(marcar(ajeno, chat, mensaje))).isIn(403, 404);
            String lista = pedir(ajeno, get("/api/conversaciones")).andReturn().getResponse().getContentAsString();
            assertThat(lista).doesNotContain(chat.toString());
        }
        String plataforma = tokenPlataforma();
        mvc.perform(get("/api/conversaciones/{id}/mensajes", chat).header("Authorization", plataforma)).andExpect(status().isForbidden());
        mvc.perform(get("/api/conversaciones/{id}/mensajes", chat)).andExpect(status().isUnauthorized());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM mensajes_conversacion WHERE conversacion_id = ?", Integer.class, chat)).isEqualTo(1);
        assertThat(leido(mensaje)).isFalse();
        // El filtro por gimnasio también los separa por sí solo, no solo el no participar.
        TenantContext.setTenant(otroGimnasio);
        assertThat(conversacionRepository.findById(chat)).isEmpty();
        assertThat(mensajeRepository.findById(mensaje)).isEmpty();
        // Y los dos que sí participan siguen pudiendo.
        leer(socio, chat, null).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        enviar(entrenador, chat, "hola").andExpect(status().isOk());
    }

    @Test
    void nadieAsignaEntrenadoresDeOtroGimnasio() throws Exception {
        UUID otroGimnasio = crearGimnasio();
        Cuenta entrenadorDeFuera = personal(otroGimnasio, "ROLE_ENTRENADOR");

        asignar(personal(otroGimnasio, "ROLE_ADMIN"), socio, entrenadorDeFuera).andExpect(status().isNotFound());
        asignar(personal(gimnasio, "ROLE_ADMIN"), socio, entrenadorDeFuera).andExpect(status().isNotFound());

        assertThat(asignado(socio)).isEqualTo(entrenador.id());
    }

    // --- Qué se entrega y qué queda leído ---

    @Test
    void unMensajeAjenoAnteriorAlUltimoVistoTambienLlega() throws Exception {
        UUID ajeno = mensaje(chat, entrenador, 1);
        UUID propio = mensaje(chat, socio, 2);

        // El socio ya tiene el suyo, de una hora posterior, y todavía no ha visto el del entrenador.
        assertThat(ids(leer(socio, chat, BASE.plusSeconds(2)))).containsExactly(ajeno);
        assertThat(ids(leer(socio, chat, BASE.plusSeconds(1)))).containsExactly(ajeno, propio);
    }

    @Test
    void loYaLeidoNoSeRepite() throws Exception {
        UUID ajeno = mensaje(chat, entrenador, 1);
        marcar(socio, chat, ajeno).andExpect(status().isNoContent());

        assertThat(ids(leer(socio, chat, BASE.plusSeconds(1)))).isEmpty();
    }

    @Test
    void soloSeMarcanComoLeidosLosQueSeMostraron() throws Exception {
        UUID visto = mensaje(chat, entrenador, 1);
        UUID sinVer = mensaje(chat, entrenador, 2);
        UUID propio = mensaje(chat, socio, 3);
        UUID otroChat = conversacion(gimnasio, socio(gimnasio, entrenador), entrenador, true);
        UUID deOtroChat = mensaje(otroChat, entrenador, 1);

        marcar(socio, chat, visto, propio, deOtroChat).andExpect(status().isNoContent());

        assertThat(leido(visto)).isTrue();
        assertThat(leido(sinVer)).isFalse();
        assertThat(leido(propio)).isFalse();
        assertThat(leido(deOtroChat)).isFalse();
        assertThat(sinLeer(socio)).isEqualTo(1);
    }

    @Test
    void marcarSinDecirCualesSeRechaza() throws Exception {
        UUID mensaje = mensaje(chat, entrenador, 1);

        pedir(socio, post("/api/conversaciones/{id}/leido", chat)).andExpect(status().isBadRequest());
        pedir(socio, post("/api/conversaciones/{id}/leido", chat).content("{}")).andExpect(status().isBadRequest());

        assertThat(leido(mensaje)).isFalse();
    }

    @Test
    void alAbrirLlegaTodoLoSinLeerAunquePaseDeCincuenta() throws Exception {
        for (int i = 0; i < 10; i++) {
            mensaje(chat, socio, i);
        }
        List<UUID> sinLeer = new ArrayList<>();
        for (int i = 10; i < 70; i++) {
            sinLeer.add(mensaje(chat, entrenador, i));
        }

        assertThat(ids(leer(socio, chat, null))).containsExactlyElementsOf(sinLeer);
        assertThat(ids(leer(entrenador, chat, null))).hasSize(60).containsAll(sinLeer.subList(10, 60));
    }

    // --- Quién puede ser entrenador ---

    @Test
    void soloSeAsignaAQuienEsEntrenador() throws Exception {
        Cuenta admin = personal(gimnasio, "ROLE_ADMIN");
        Cuenta recepcion = personal(gimnasio, "ROLE_RECEPCIONISTA");
        Cuenta otro = personal(gimnasio, "ROLE_ENTRENADOR");

        asignar(admin, socio, recepcion).andExpect(status().isBadRequest());
        asignar(admin, socio, admin).andExpect(status().isBadRequest());
        assertThat(asignado(socio)).isEqualTo(entrenador.id());

        asignar(admin, socio, otro).andExpect(status().isNoContent());
        assertThat(asignado(socio)).isEqualTo(otro.id());
    }

    @Test
    void conAlguienQueNoEsEntrenadorElSocioVeQueNoTiene() throws Exception {
        mensaje(chat, entrenador, 1);
        assertThat(sinLeer(socio)).isEqualTo(1);
        cambiarRol(entrenador, "ROLE_RECEPCIONISTA");

        pedir(socio, post("/api/conversaciones")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("Tu gimnasio aún no te asigna entrenador"));
        // Tampoco le queda un contador que no podría bajar, ni a quién escribir.
        assertThat(sinLeer(socio)).isZero();
        enviar(socio, chat, "¿hola?").andExpect(status().isForbidden());
        JsonNode ficha = enLista(personal(gimnasio, "ROLE_ADMIN"), socio);
        assertThat(ficha.get("entrenadorAsignadoId").isNull()).isTrue();
        assertThat(ficha.get("entrenadorAsignado").isNull()).isTrue();
    }

    @Test
    void unaRutinaSoloAsignaAQuienEsEntrenador() {
        Cuenta admin = personal(gimnasio, "ROLE_ADMIN");
        Cuenta sinEntrenador = socio(gimnasio, null);
        ponerEnLaMismaSucursal();
        TenantContext.setTenant(gimnasio);

        rutinaService.crearRutinaPersonalizada(rutina(sinEntrenador, admin));
        assertThat(asignado(sinEntrenador)).isNull();
        rutinaService.crearRutinaGlobal(rutina(null, admin));
        assertThat(asignado(sinEntrenador)).isNull();

        rutinaService.crearRutinaPersonalizada(rutina(sinEntrenador, entrenador));
        assertThat(asignado(sinEntrenador)).isEqualTo(entrenador.id());
    }

    @Test
    void laRutinaDeUnEntrenadorReemplazaAQuienNoLoEs() throws Exception {
        cambiarRol(entrenador, "ROLE_RECEPCIONISTA");
        Cuenta nuevo = personal(gimnasio, "ROLE_ENTRENADOR");
        ponerEnLaMismaSucursal();
        TenantContext.setTenant(gimnasio);

        rutinaService.crearRutinaPersonalizada(rutina(socio, nuevo));

        assertThat(asignado(socio)).isEqualTo(nuevo.id());
        // El chat anterior se cierra ya: si esa persona vuelve a ser entrenadora, no escribe donde nadie lee.
        assertThat(activa(chat)).isFalse();
        pedir(socio, post("/api/conversaciones")).andExpect(status().isOk())
                .andExpect(jsonPath("$.entrenadorId").value(nuevo.id().toString()));
    }

    @Test
    void siElChatAbiertoEsConOtroEntrenadorSeCierraYEmpiezaUnoNuevo() throws Exception {
        Cuenta nuevo = personal(gimnasio, "ROLE_ENTRENADOR");
        jdbc.update("UPDATE socios SET entrenador_asignado_id = ? WHERE usuario_id = ?", nuevo.id(), socio.id());

        pedir(socio, post("/api/conversaciones")).andExpect(status().isOk())
                .andExpect(jsonPath("$.entrenadorId").value(nuevo.id().toString()));
        assertThat(activa(chat)).isFalse();
    }

    // --- Contador ---

    @Test
    void elContadorDelSocioSoloMiraLaConversacionActiva() throws Exception {
        UUID cerrada = conversacion(gimnasio, socio, personal(gimnasio, "ROLE_ENTRENADOR"), false);
        mensaje(cerrada, entrenador, 1);
        mensaje(cerrada, entrenador, 2);
        assertThat(sinLeer(socio)).isZero();

        mensaje(chat, entrenador, 3);
        assertThat(sinLeer(socio)).isEqualTo(1);
    }

    @Test
    void elContadorDelEntrenadorNoCuentaChatsQueNoVe() throws Exception {
        UUID norte = sucursal(gimnasio);
        UUID sur = sucursal(gimnasio);
        mensaje(chat, socio, 1);
        jdbc.update("UPDATE personal SET sucursal_id = ? WHERE usuario_id = ?", norte, entrenador.id());
        jdbc.update("UPDATE socios SET sucursal_id = ? WHERE usuario_id = ?", norte, socio.id());
        assertThat(sinLeer(entrenador)).isEqualTo(1);

        jdbc.update("UPDATE socios SET sucursal_id = ? WHERE usuario_id = ?", sur, socio.id());

        assertThat(json(pedir(entrenador, get("/api/conversaciones")))).isEmpty();
        assertThat(sinLeer(entrenador)).isZero();
    }

    // --- Apoyo ---

    private ResultActions pedir(Cuenta cuenta, MockHttpServletRequestBuilder pedido) throws Exception {
        return mvc.perform(pedido.header("Authorization", cuenta.token()).contentType(MediaType.APPLICATION_JSON)
                .header("Accept", "application/json, application/problem+json;q=0.9"));
    }

    private ResultActions leer(Cuenta cuenta, UUID conversacion, Instant despues) throws Exception {
        MockHttpServletRequestBuilder pedido = get("/api/conversaciones/{id}/mensajes", conversacion);
        return pedir(cuenta, despues == null ? pedido : pedido.param("despues", despues.toString()));
    }

    private ResultActions enviar(Cuenta cuenta, UUID conversacion, String texto) throws Exception {
        return pedir(cuenta, post("/api/conversaciones/{id}/mensajes", conversacion).content("{\"texto\":\"" + texto + "\"}"));
    }

    private ResultActions marcar(Cuenta cuenta, UUID conversacion, UUID... mensajes) throws Exception {
        String ids = Arrays.stream(mensajes).map(id -> "\"" + id + "\"").collect(Collectors.joining(","));
        return pedir(cuenta, post("/api/conversaciones/{id}/leido", conversacion).content("{\"mensajeIds\":[" + ids + "]}"));
    }

    private ResultActions asignar(Cuenta quien, Cuenta aSocio, Cuenta aEntrenador) throws Exception {
        return pedir(quien, put("/api/socios/{id}/entrenador", aSocio.id()).content("{\"entrenadorId\":\"" + aEntrenador.id() + "\"}"));
    }

    private long sinLeer(Cuenta cuenta) throws Exception {
        return json(pedir(cuenta, get("/api/mensajes/no-leidos"))).get("total").asLong();
    }

    private JsonNode enLista(Cuenta quien, Cuenta buscado) throws Exception {
        for (JsonNode fila : json(pedir(quien, get("/api/socios")))) {
            if (buscado.id().toString().equals(fila.get("id").asString())) {
                return fila;
            }
        }
        throw new AssertionError("El socio no está en la lista");
    }

    private JsonNode json(ResultActions respuesta) throws Exception {
        return objectMapper.readTree(respuesta.andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private List<UUID> ids(ResultActions respuesta) throws Exception {
        List<UUID> ids = new ArrayList<>();
        json(respuesta).forEach(fila -> ids.add(UUID.fromString(fila.get("id").asString())));
        return ids;
    }

    private static int estado(ResultActions respuesta) {
        return respuesta.andReturn().getResponse().getStatus();
    }

    private Cuenta personal(UUID deGimnasio, String rol) {
        Cuenta cuenta = crearCuenta(deGimnasio, rol);
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Personal', 'Prueba')",
                cuenta.id(), deGimnasio);
        return cuenta;
    }

    private Cuenta socio(UUID deGimnasio, Cuenta conEntrenador) {
        Cuenta cuenta = crearCuenta(deGimnasio, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, entrenador_asignado_id) VALUES (?, ?, 'Socio', 'Prueba', ?)",
                cuenta.id(), deGimnasio, conEntrenador == null ? null : conEntrenador.id());
        return cuenta;
    }

    private void cambiarRol(Cuenta cuenta, String rol) {
        jdbc.update("UPDATE usuarios SET rol_id = (SELECT id FROM roles WHERE nombre = ?) WHERE id = ?", rol, cuenta.id());
    }

    private UUID sucursal(UUID deGimnasio) {
        return jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, ?, 'Managua', 50, '06:00', '22:00') RETURNING id", UUID.class, deGimnasio, "Sucursal " + UUID.randomUUID());
    }

    /** Un entrenador solo asigna rutinas dentro de su sucursal. */
    private void ponerEnLaMismaSucursal() {
        UUID sucursal = sucursal(gimnasio);
        jdbc.update("UPDATE personal SET sucursal_id = ? WHERE gimnasio_id = ?", sucursal, gimnasio);
        jdbc.update("UPDATE socios SET sucursal_id = ? WHERE gimnasio_id = ?", sucursal, gimnasio);
    }

    private UUID conversacion(UUID deGimnasio, Cuenta conSocio, Cuenta conEntrenador, boolean activa) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO conversaciones (id, gimnasio_id, socio_id, entrenador_id, activa, creada_en) VALUES (?, ?, ?, ?, ?, ?)",
                id, deGimnasio, conSocio.id(), conEntrenador.id(), activa, hora(BASE));
        return id;
    }

    private UUID mensaje(UUID conversacion, Cuenta autor, int segundos) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO mensajes_conversacion (id, gimnasio_id, conversacion_id, autor_id, autor_rol, texto, enviado_en) "
                        + "SELECT ?, c.gimnasio_id, c.id, u.id, r.nombre, 'hola', ? FROM conversaciones c, usuarios u JOIN roles r ON r.id = u.rol_id "
                        + "WHERE c.id = ? AND u.id = ?", id, hora(BASE.plusSeconds(segundos)), conversacion, autor.id());
        return id;
    }

    private boolean leido(UUID mensaje) {
        return jdbc.queryForObject("SELECT leido_en IS NOT NULL FROM mensajes_conversacion WHERE id = ?", Boolean.class, mensaje);
    }

    private boolean activa(UUID conversacion) {
        return jdbc.queryForObject("SELECT activa FROM conversaciones WHERE id = ?", Boolean.class, conversacion);
    }

    private UUID asignado(Cuenta deSocio) {
        return jdbc.queryForObject("SELECT entrenador_asignado_id FROM socios WHERE usuario_id = ?", UUID.class, deSocio.id());
    }

    private RutinaRequest rutina(Cuenta paraSocio, Cuenta deEntrenador) {
        RutinaDetalleRequest detalle = new RutinaDetalleRequest();
        detalle.setIdEjercicio(jdbc.queryForObject("SELECT MIN(id) FROM ejercicios", Long.class));
        detalle.setSeries(3);
        detalle.setRepeticiones(10);
        RutinaRequest rutina = new RutinaRequest();
        rutina.setIdSocio(paraSocio == null ? null : paraSocio.id());
        rutina.setIdEntrenador(deEntrenador.id());
        rutina.setEsGlobal(paraSocio == null);
        rutina.setNombre("Rutina de prueba");
        rutina.setDetalles(List.of(detalle));
        return rutina;
    }

    private static OffsetDateTime hora(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }
}
