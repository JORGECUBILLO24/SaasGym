package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** El mismo ejercicio en dos días de una rutina: se guarda, y cada día se completa por separado. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class EjercicioEnVariosDiasIntegracionTest extends EntrenamientosPostgresBase {

    private static final LocalDate LUNES = LocalDate.of(2026, 12, 14);
    private static final LocalDate MARTES = LUNES.plusDays(1);
    private static final LocalDate JUEVES = LUNES.plusDays(3);
    private static final LocalDate VIERNES = LUNES.plusDays(4);

    @MockitoBean private NotificacionService notificaciones;

    private Cuenta admin;
    private Cuenta socio;
    private UUID entrenador;
    private Long press;
    private Long remo;

    @BeforeEach
    void preparar() {
        hoyEs(VIERNES);
        admin = crearCuentaEn(gimnasioA, "ROLE_ADMIN");
        socio = crearSocio(gimnasioA);
        entrenador = crearCuentaEn(gimnasioA, "ROLE_ENTRENADOR").id();
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Coach', 'IT')",
                entrenador, gimnasioA);
        press = ejercicios.get(0);
        remo = ejercicios.get(1);
        // Un entrenador solo asigna rutinas a socios de su sucursal.
        UUID sucursal = jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, "
                + "horario_cierre) VALUES (?, 'IT', 'Managua', 50, '06:00', '22:00') RETURNING id", UUID.class, gimnasioA);
        jdbc.update("UPDATE socios SET sucursal_id = ? WHERE usuario_id = ?", sucursal, socio.id());
        jdbc.update("UPDATE personal SET sucursal_id = ? WHERE usuario_id = ?", sucursal, entrenador);
    }

    /** Antes que la limpieza común: el gimnasio no se puede borrar con sucursales. */
    @AfterEach
    void borrarSucursal() {
        jdbc.update("UPDATE socios SET sucursal_id = NULL WHERE gimnasio_id = ?", gimnasioA);
        jdbc.update("UPDATE personal SET sucursal_id = NULL WHERE gimnasio_id = ?", gimnasioA);
        jdbc.update("DELETE FROM sucursales WHERE gimnasio_id = ?", gimnasioA);
    }

    @Test
    void elMismoEjercicioPuedeIrEnDosDias() throws Exception {
        crear(dia(press, 1, 3), dia(press, 4, 3)).andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));

        assertThat(planDelSocio()).containsExactly(press + "/1", press + "/4");
        assertThat(rutina().get("planificadosSemana").asInt()).isEqualTo(2);
    }

    @Test
    void dosVecesElMismoDiaNoSeGuarda() throws Exception {
        crear(dia(press, 1, 3), dia(press, 1, 3)).andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(400));
        // Sin día significa que toca todos: tampoco puede convivir con el lunes.
        crear(dia(press, null, 3), dia(press, 1, 3)).andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(400));
        crear(dia(press, 1, 3), dia(press, null, 3)).andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(400));

        assertThat(rutinasDelSocio()).isZero();
    }

    @Test
    void editarConRepetidosConservaLoCompletado() throws Exception {
        crear(dia(press, 1, 3), dia(press, 4, 3));
        String id = rutina().get("id").asString();
        marcar(id, press, LUNES, true);
        List<String> antes = historial(id);

        como(admin, put("/api/rutinas/" + id), cuerpo(false, dia(press, 1, 5), dia(press, 4, 3), dia(remo, 4, 3)))
                .andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));

        assertThat(historial(id)).isEqualTo(antes);
        assertThat(hechos()).containsExactly(true, false, false);
    }

    @Test
    void unaRutinaParaTodosConRepetidosLlegaACadaSocio() throws Exception {
        Cuenta otro = crearSocio(gimnasioA);
        // La rutina para todos de un entrenador llega a los socios de su sucursal.
        jdbc.update("UPDATE socios SET sucursal_id = (SELECT sucursal_id FROM socios WHERE usuario_id = ?) WHERE usuario_id = ?",
                socio.id(), otro.id());

        como(admin, post("/api/rutinas"), cuerpo(true, dia(press, 1, 3), dia(press, 4, 3)))
                .andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));

        for (Cuenta cada : List.of(socio, otro)) {
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM detalle_rutinas d JOIN rutinas r ON r.id = d.rutina_id "
                    + "WHERE r.socio_id = ?", Integer.class, cada.id())).isEqualTo(2);
        }
    }

    @Test
    void marcarElLunesNoMarcaElJueves() throws Exception {
        crear(dia(press, 1, 3), dia(press, 4, 3));

        marcar(rutina().get("id").asString(), press, LUNES, true);

        assertThat(hechos()).containsExactly(true, false);
        assertThat(rutina().get("completadosSemana").asInt()).isEqualTo(1);
        assertThat(rutina().get("progresoSemana").asDouble()).isEqualTo(0.5);
    }

    @Test
    void marcarElJuevesNoMarcaElLunes() throws Exception {
        crear(dia(press, 1, 3), dia(press, 4, 3));

        marcar(rutina().get("id").asString(), press, JUEVES, true);

        assertThat(hechos()).containsExactly(false, true);
    }

    @Test
    void hacerloOtroDiaCompletaUnSoloPendiente() throws Exception {
        crear(dia(press, 1, 3), dia(press, 4, 3));
        String id = rutina().get("id").asString();

        marcar(id, press, MARTES, true);
        assertThat(hechos()).containsExactly(true, false);

        marcar(id, press, VIERNES, true);
        assertThat(hechos()).containsExactly(true, true);
        assertThat(rutina().get("completadosSemana").asInt()).isEqualTo(2);
    }

    @Test
    void elDiaQueCoincideTienePreferenciaSobreElHechoOtroDia() throws Exception {
        crear(dia(press, 1, 3), dia(press, 4, 3));
        String id = rutina().get("id").asString();

        marcar(id, press, MARTES, true);
        marcar(id, press, LUNES, true);

        // Lo del lunes es del lunes; lo del martes pasa a cubrir el jueves.
        assertThat(hechos()).containsExactly(true, true);
    }

    @Test
    void lasSeriesCompletanElDiaConLoQuePideEseDia() throws Exception {
        crear(dia(press, 1, 4), dia(press, 4, 2));
        UUID id = UUID.fromString(rutina().get("id").asString());

        hoyEs(JUEVES);
        series(id, 2);
        assertThat(historial(id.toString())).containsExactly(press + "@" + JUEVES);
        assertThat(hechos()).containsExactly(false, true);
    }

    @Test
    void dosSeriesNoCompletanElDiaQuePideCuatro() throws Exception {
        crear(dia(press, 1, 4), dia(press, 4, 2));
        UUID id = UUID.fromString(rutina().get("id").asString());

        hoyEs(LUNES);
        series(id, 2);
        assertThat(historial(id.toString())).isEmpty();

        // Un día sin programar cubre el primer pendiente, el lunes: también pide cuatro.
        hoyEs(MARTES);
        series(id, 2);
        assertThat(historial(id.toString())).isEmpty();
        series(id, 4);
        assertThat(historial(id.toString())).containsExactly(press + "@" + MARTES);
    }

    // --- Ayudas ---

    private void hoyEs(LocalDate fecha) {
        FechaNegocio.usarReloj(Clock.fixed(fecha.atTime(12, 0).atZone(FechaNegocio.zona()).toInstant(), FechaNegocio.zona()));
    }

    private Map<String, Object> dia(Long ejercicio, Integer diaSemana, int series) {
        Map<String, Object> detalle = new LinkedHashMap<>();
        detalle.put("idEjercicio", ejercicio);
        detalle.put("diaSemana", diaSemana);
        detalle.put("series", series);
        detalle.put("repeticiones", 10);
        return detalle;
    }

    @SafeVarargs
    private Map<String, Object> cuerpo(boolean global, Map<String, Object>... detalles) {
        List<Map<String, Object>> enOrden = new ArrayList<>();
        for (Map<String, Object> detalle : detalles) {
            detalle.put("orden", enOrden.size() + 1);
            enOrden.add(detalle);
        }
        Map<String, Object> cuerpo = new LinkedHashMap<>();
        cuerpo.put("idSocio", global ? null : socio.id());
        cuerpo.put("idEntrenador", entrenador);
        cuerpo.put("esGlobal", global);
        cuerpo.put("nombre", "Rutina IT");
        cuerpo.put("detalles", enOrden);
        return cuerpo;
    }

    private ResultActions como(Cuenta cuenta, MockHttpServletRequestBuilder pedido, Object cuerpo) throws Exception {
        return mvc.perform(pedido.header("Authorization", cuenta.autorizacion())
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
    }

    @SafeVarargs
    private ResultActions crear(Map<String, Object>... detalles) throws Exception {
        return como(admin, post("/api/rutinas"), cuerpo(false, detalles));
    }

    private void marcar(String rutina, Long ejercicio, LocalDate fecha, boolean completado) throws Exception {
        como(socio, post("/api/rutinas/" + rutina + "/ejercicios/" + ejercicio + "/completar"),
                Map.of("completado", completado, "fecha", fecha.toString()))
                .andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));
    }

    private void series(UUID rutina, int cuantas) throws Exception {
        UUID sesion = UUID.randomUUID();
        List<Map<String, Object>> series = new ArrayList<>();
        for (int numero = 1; numero <= cuantas; numero++) {
            series.add(serie(UUID.randomUUID(), press, numero, "40", 10, 1));
        }
        sincronizar(socio, envio(socio, sesion(sesion, rutina, FechaNegocio.instante(), series)));
    }

    /** La rutina más reciente del socio, tal como la entrega la API. */
    private JsonNode rutina() throws Exception {
        JsonNode todas = json.readTree(mvc.perform(get("/api/rutinas").header("Authorization", admin.autorizacion()))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
        for (JsonNode rutina : todas) {
            if (rutina.get("socioId").asString().equals(socio.id().toString())) {
                return rutina;
            }
        }
        throw new AssertionError("El socio no tiene rutina: " + todas);
    }

    private List<String> planDelSocio() throws Exception {
        List<String> plan = new ArrayList<>();
        rutina().get("ejercicios").forEach(e -> plan.add(e.get("ejercicioId").asLong() + "/" + e.get("diaSemana").asInt()));
        return plan;
    }

    private List<Boolean> hechos() throws Exception {
        List<Boolean> hechos = new ArrayList<>();
        rutina().get("ejercicios").forEach(e -> hechos.add(e.get("completadoEstaSemana").asBoolean()));
        return hechos;
    }

    private int rutinasDelSocio() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM rutinas WHERE socio_id = ?", Integer.class, socio.id());
    }

    private List<String> historial(String rutina) {
        return jdbc.queryForList("SELECT ejercicio_id || '@' || fecha FROM ejercicios_completados "
                + "WHERE rutina_id = ?::uuid ORDER BY fecha", String.class, rutina);
    }
}
