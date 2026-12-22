package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/** Lo común de las pruebas de suscripciones: el reloj del gimnasio fijo y las llamadas de la plataforma. */
abstract class SuscripcionesPostgresBase extends IntegracionPostgresBase {

    static final String CLAVE = "ClaveDePrueba123!";
    static final String PROBLEMA = "application/json, application/problem+json";
    static final ZoneId MANAGUA = ZoneId.of("America/Managua");
    /** El día en que ocurre casi todo; lo demás se cuenta desde aquí. */
    static final LocalDate HOY = LocalDate.of(2027, 3, 10);

    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired ObjectMapper objectMapper;
    @Autowired WebApplicationContext contexto;
    @MockitoBean NotificacionService notificacionService;

    MockMvc mvc;
    Cuenta plataforma;

    @BeforeEach
    void prepararPlataforma() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
        plataforma = crearCuenta(Gimnasio.PLATAFORMA_ID, "ROLE_SUPERADMIN");
        es(HOY);
    }

    @AfterEach
    void restablecerReloj() {
        FechaNegocio.restablecer();
    }

    static void es(LocalDate dia) {
        es(dia.atTime(10, 0));
    }

    /** Hora de Managua. */
    static void es(LocalDateTime hora) {
        FechaNegocio.usarReloj(Clock.fixed(hora.atZone(MANAGUA).toInstant(), MANAGUA));
    }

    static String ruta(UUID gimnasio, String resto) {
        return "/api/plataforma/gimnasios/" + gimnasio + resto;
    }

    ResultActions pedir(MockHttpServletRequestBuilder peticion, String token) throws Exception {
        return mvc.perform(peticion.header("Authorization", token).header("Accept", PROBLEMA)
                .contentType(MediaType.APPLICATION_JSON));
    }

    JsonNode json(ResultActions respuesta) throws Exception {
        return objectMapper.readTree(respuesta.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    ResultActions vigencia(UUID gimnasio, String modalidad, LocalDate vence, boolean confirmar) throws Exception {
        return pedir(put(ruta(gimnasio, "/suscripcion/vigencia")).content("""
                {"modalidad":"%s","venceEl":%s,"confirmarSuspension":%s}
                """.formatted(modalidad, vence == null ? "null" : "\"" + vence + "\"", confirmar)), plataforma.token());
    }

    /** Deja al gimnasio con cobro y pagado hasta ese día. */
    void conCobroHasta(UUID gimnasio, LocalDate vence) throws Exception {
        vigencia(gimnasio, "COBRO", vence, true).andExpect(status().isOk());
    }

    /** Suspendido por pago desde hace un día. */
    UUID gimnasioSuspendidoPorPago() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);
        es(HOY.plusDays(5));
        return gimnasio;
    }

    ResultActions precio(UUID gimnasio, String base, String moneda, String extras) throws Exception {
        return pedir(put(ruta(gimnasio, "/suscripcion/precio")).content("""
                {"precioBase":%s,"monedaCobro":"%s","extras":%s}
                """.formatted(base, moneda, extras)), plataforma.token());
    }

    static String pagoJson(UUID clave, LocalDate fecha, String monto, int meses) {
        return """
                {"clave":"%s","fecha":"%s","monto":%s,"metodo":"Transferencia","meses":%d,"nota":"Prueba"}
                """.formatted(clave, fecha, monto, meses);
    }

    ResultActions pagar(UUID gimnasio, String cuerpo) throws Exception {
        return pedir(post(ruta(gimnasio, "/suscripcion/pagos")).content(cuerpo), plataforma.token());
    }

    /** Registra un pago nuevo, con fecha de hoy, y devuelve la respuesta. */
    JsonNode pagar(UUID gimnasio, int meses) throws Exception {
        return json(pagar(gimnasio, pagoJson(UUID.randomUUID(), FechaNegocio.hoy(), "11.50", meses))
                .andExpect(status().isCreated()));
    }

    ResultActions dias(UUID gimnasio, UUID clave, int dias) throws Exception {
        return pedir(post(ruta(gimnasio, "/suscripcion/dias"))
                .content("{\"clave\":\"%s\",\"dias\":%d}".formatted(clave, dias)), plataforma.token());
    }

    ResultActions anular(UUID gimnasio, String pago, boolean confirmar) throws Exception {
        return pedir(post(ruta(gimnasio, "/suscripcion/pagos/" + pago + "/anular"))
                .content("{\"motivo\":\"Se anotó mal\",\"confirmarSuspension\":" + confirmar + "}"), plataforma.token());
    }

    JsonNode detalle(UUID gimnasio) throws Exception {
        return json(pedir(get(ruta(gimnasio, "")), plataforma.token()).andExpect(status().isOk()));
    }

    JsonNode suscripcion(UUID gimnasio) throws Exception {
        return detalle(gimnasio).get("suscripcion");
    }

    String estado(UUID gimnasio) throws Exception {
        return suscripcion(gimnasio).get("estado").asString();
    }

    LocalDate vence(UUID gimnasio) throws Exception {
        JsonNode fecha = suscripcion(gimnasio).get("proximoCobro");
        return fecha.isNull() ? null : LocalDate.parse(fecha.asString());
    }

    JsonNode deLaLista(UUID gimnasio) throws Exception {
        for (JsonNode fila : json(pedir(get("/api/plataforma/gimnasios"), plataforma.token()).andExpect(status().isOk()))) {
            if (gimnasio.toString().equals(fila.get("id").asString())) {
                return fila;
            }
        }
        throw new AssertionError("El gimnasio no está en la lista");
    }

    ResultActions entrar(UUID gimnasio, Cuenta cuenta, String clave) throws Exception {
        return mvc.perform(post("/api/auth/login").header("Accept", PROBLEMA).contentType(MediaType.APPLICATION_JSON)
                .header("X-Forwarded-For", "ip-" + UUID.randomUUID())
                .content("{\"email\":\"%s\",\"password\":\"%s\",\"gimnasioSlug\":\"gym-%s\"}"
                        .formatted(cuenta.correo(), clave, gimnasio)));
    }

    Cuenta conClave(UUID gimnasio, String rol) {
        return crearCuenta(gimnasio, rol, passwordEncoder.encode(CLAVE));
    }

    UUID socio(UUID gimnasio, String nombre) {
        UUID id = crearCuenta(gimnasio, "ROLE_SOCIO").id();
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, ?, 'Prueba')",
                id, gimnasio, nombre);
        return id;
    }
}
