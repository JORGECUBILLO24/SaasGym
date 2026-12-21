package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.dto.RutinaDetalleRequest;
import ni.edu.uam.GimnasioAPI.dto.RutinaRequest;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.services.RutinaService;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** La última vez, el récord y el historial de un ejercicio. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class LecturaEntrenamientosIntegracionTest extends EntrenamientosPostgresBase {

    @Autowired private RutinaService rutinaService;

    private Cuenta socio;
    private Long press;
    private Long remo;
    private UUID rutina;

    @BeforeEach
    void preparar() {
        socio = crearSocio(gimnasioA);
        press = ejercicios.get(0);
        remo = ejercicios.get(1);
        rutina = crearRutina(socio, "Pecho", 3, press, remo);
    }

    /** Entrena un día a las 6 p. m. de Managua; cada serie es "peso x repeticiones". */
    private List<UUID> entrenar(String dia, UUID deRutina, Long ejercicio, String... hechas) throws Exception {
        FechaNegocio.usarReloj(Clock.fixed(LocalDate.parse(dia).atTime(18, 0)
                .atZone(ZoneId.of("America/Managua")).toInstant(), ZoneId.of("America/Managua")));
        List<UUID> ids = new ArrayList<>();
        List<Map<String, Object>> series = new ArrayList<>();
        for (String hecha : hechas) {
            String[] partes = hecha.split("x");
            UUID id = UUID.randomUUID();
            ids.add(id);
            series.add(serie(id, ejercicio, ids.size(), partes[0], Integer.parseInt(partes[1]), 1));
        }
        sincronizar(socio, envio(socio, sesion(UUID.randomUUID(), deRutina, FechaNegocio.instante(), series)));
        return ids;
    }

    private void corregir(UUID id, Long ejercicio, String peso, int repeticiones, boolean eliminada) throws Exception {
        assertThat(estados(sincronizar(socio, envio(socio, UUID.randomUUID(), null,
                con(serie(id, ejercicio, 1, peso, repeticiones, 2), "eliminada", eliminada))))).containsExactly("GUARDADA");
    }

    private JsonNode resumenDe(Long ejercicio) throws Exception {
        for (JsonNode nodo : leer(socio, "/resumen").get("ejercicios")) {
            if (nodo.get("ejercicioId").asLong() == ejercicio) {
                return nodo;
            }
        }
        return null;
    }

    private String record(Long ejercicio) throws Exception {
        JsonNode record = resumenDe(ejercicio).get("record");
        return record.isNull() ? null : new BigDecimal(record.get("pesoKg").asString()).stripTrailingZeros().toPlainString()
                + "x" + record.get("repeticiones").asInt() + "@" + record.get("fecha").asString();
    }

    private static List<String> series(JsonNode sesion) {
        List<String> series = new ArrayList<>();
        sesion.get("series").forEach(serie -> series.add(serie.get("numero").asInt() + ":" + serie.get("pesoKg").asDouble()
                + "x" + serie.get("repeticiones").asInt()));
        return series;
    }

    // --- Resumen ---

    @Test
    void elResumenTieneLaFormaDelPlan() throws Exception {
        List<UUID> viejas = entrenar("2026-12-04", rutina, press, "45x6");
        List<UUID> ultimas = entrenar("2026-12-18", rutina, press, "40x10", "40x8");

        JsonNode resumen = leer(socio, "/resumen");

        assertThat(resumen.propertyNames()).containsExactly("ejercicios");
        assertThat(resumen.get("ejercicios")).hasSize(1);
        JsonNode nodo = resumen.get("ejercicios").get(0);
        assertThat(nodo.propertyNames()).containsExactlyInAnyOrder("ejercicioId", "ultimaSesion", "record");
        assertThat(nodo.get("ultimaSesion").propertyNames()).containsExactlyInAnyOrder("id", "fecha", "series");
        assertThat(nodo.get("ultimaSesion").get("fecha").asString()).isEqualTo("2026-12-18");
        assertThat(series(nodo.get("ultimaSesion"))).containsExactly("1:40.0x10", "2:40.0x8");
        JsonNode primera = nodo.get("ultimaSesion").get("series").get(0);
        assertThat(primera.propertyNames()).containsExactlyInAnyOrder("id", "numero", "pesoKg", "repeticiones", "revision");
        assertThat(primera.get("id").asString()).isEqualTo(ultimas.get(0).toString());
        assertThat(primera.get("revision").asInt()).isEqualTo(1);
        assertThat(nodo.get("record").propertyNames()).containsExactlyInAnyOrder("serieId", "pesoKg", "repeticiones", "fecha");
        assertThat(nodo.get("record").get("serieId").asString()).isEqualTo(viejas.get(0).toString());
        assertThat(record(press)).isEqualTo("45x6@2026-12-04");
    }

    @Test
    void sinHistorialNoHayNadaYNadaSeGuardaEnCache() throws Exception {
        mvc.perform(get("/api/entrenamientos/resumen").header("Authorization", socio.autorizacion())).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        mvc.perform(get("/api/entrenamientos/ejercicios/" + press + "/series").header("Authorization", socio.autorizacion()))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", containsString("no-store")));
        assertThat(leer(socio, "/resumen").get("ejercicios")).isEmpty();
    }

    @Test
    void soloSalenLosEjerciciosQueHoyEstanEnAlgunaRutina() throws Exception {
        Long sentadilla = ejercicios.get(2);
        entrenar("2026-12-04", rutina, sentadilla, "80x5");
        assertThat(leer(socio, "/resumen").get("ejercicios")).isEmpty();
        crearRutina(socio, "Pierna", 3, sentadilla);
        assertThat(record(sentadilla)).isEqualTo("80x5@2026-12-04");
    }

    @Test
    void laUltimaVezEsLaMasRecienteEnCualquierRutinaAunqueSeSubaDespues() throws Exception {
        UUID otra = crearRutina(socio, "Torso", 3, press);
        entrenar("2026-12-18", otra, press, "42.5x8");
        entrenar("2026-12-10", rutina, press, "40x10");
        assertThat(resumenDe(press).get("ultimaSesion").get("fecha").asString()).isEqualTo("2026-12-18");
        assertThat(series(resumenDe(press).get("ultimaSesion"))).containsExactly("1:42.5x8");
    }

    @Test
    void loBorradoNoCuentaComoUltimaVez() throws Exception {
        entrenar("2026-12-10", rutina, press, "40x10");
        List<UUID> ultima = entrenar("2026-12-18", rutina, press, "42.5x8", "42.5x7");
        corregir(ultima.get(0), press, "42.5", 8, true);
        assertThat(series(resumenDe(press).get("ultimaSesion"))).containsExactly("2:42.5x7");
        corregir(ultima.get(1), press, "42.5", 7, true);
        assertThat(resumenDe(press).get("ultimaSesion").get("fecha").asString()).isEqualTo("2026-12-10");
    }

    @Test
    void cadaEjercicioTraeSoloSusSeriesDeLaSesionCompartida() throws Exception {
        FechaNegocio.usarReloj(Clock.fixed(Instant.parse("2026-12-18T23:00:00Z"), ZoneId.of("America/Managua")));
        sincronizar(socio, envio(socio, UUID.randomUUID(), rutina,
                serie(UUID.randomUUID(), press, 2, "40", 9, 1), serie(UUID.randomUUID(), remo, 1, "30", 12, 1),
                serie(UUID.randomUUID(), press, 1, "40", 10, 1)));
        assertThat(series(resumenDe(press).get("ultimaSesion"))).containsExactly("1:40.0x10", "2:40.0x9");
        assertThat(series(resumenDe(remo).get("ultimaSesion"))).containsExactly("1:30.0x12");
    }

    // --- Récord: cada fila de la tabla de la sección 5 del plan ---

    @Test
    void masPesoEsRecordAunqueSeanMenosRepeticiones() throws Exception {
        entrenar("2026-12-01", rutina, press, "40x10");
        assertThat(record(press)).isEqualTo("40x10@2026-12-01");
        entrenar("2026-12-02", rutina, press, "45x6");
        assertThat(record(press)).isEqualTo("45x6@2026-12-02");
    }

    @Test
    void conElMismoPesoGananMasRepeticionesYRepetirloConservaLaPrimeraFecha() throws Exception {
        entrenar("2026-12-01", rutina, press, "45x6");
        entrenar("2026-12-02", rutina, press, "45x6");
        assertThat(record(press)).isEqualTo("45x6@2026-12-01");
        entrenar("2026-12-03", rutina, press, "45x8");
        assertThat(record(press)).isEqualTo("45x8@2026-12-03");
    }

    @Test
    void menosPesoConMasRepeticionesNoEsRecord() throws Exception {
        entrenar("2026-12-01", rutina, press, "45x6");
        entrenar("2026-12-02", rutina, press, "40x15");
        assertThat(record(press)).isEqualTo("45x6@2026-12-01");
    }

    @Test
    void sinPesoCuentanLasRepeticiones() throws Exception {
        entrenar("2026-12-01", rutina, press, "0x12", "0x15", "0x9");
        assertThat(record(press)).isEqualTo("0x15@2026-12-01");
    }

    @Test
    void corregirOBorrarElRecordDejaLaSiguienteMejor() throws Exception {
        entrenar("2026-12-01", rutina, press, "40x10");
        entrenar("2026-12-02", rutina, press, "42.5x8");
        // Un dedazo: 400 en vez de 40.
        UUID dedazo = entrenar("2026-12-03", rutina, press, "400x10").get(0);
        assertThat(record(press)).isEqualTo("400x10@2026-12-03");
        corregir(dedazo, press, "45", 5, false);
        assertThat(record(press)).isEqualTo("45x5@2026-12-03");
        assertThat(estados(sincronizar(socio, envio(socio, UUID.randomUUID(), null,
                con(serie(dedazo, press, 1, "45", 5, 3), "eliminada", true))))).containsExactly("GUARDADA");
        assertThat(record(press)).isEqualTo("42.5x8@2026-12-02");
    }

    @Test
    void lasMaquinasAsistidasNoTienenRecordPeroSiUltimaVez() throws Exception {
        Long asistida = jdbc.queryForObject("SELECT id FROM ejercicios WHERE codigo = '0017'", Long.class);
        UUID espalda = crearRutina(socio, "Espalda", 3, asistida);
        entrenar("2026-12-01", espalda, asistida, "30x8");
        assertThat(record(asistida)).isNull();
        assertThat(series(resumenDe(asistida).get("ultimaSesion"))).containsExactly("1:30.0x8");
    }

    // --- Historial ---

    @Test
    void elHistorialVaDeLoNuevoALoViejoConLimiteYFecha() throws Exception {
        entrenar("2026-12-01", rutina, press, "40x10", "40x9");
        entrenar("2026-12-02", rutina, remo, "30x12");
        entrenar("2026-12-03", rutina, press, "41x10");
        entrenar("2026-12-04", rutina, press, "42x10");
        String ruta = "/ejercicios/" + press + "/series";

        JsonNode todo = leer(socio, ruta);
        assertThat(fechas(todo)).containsExactly("2026-12-04", "2026-12-03", "2026-12-01");
        assertThat(todo.get(0).propertyNames()).containsExactlyInAnyOrder("id", "fecha", "series");
        assertThat(series(todo.get(2))).containsExactly("1:40.0x10", "2:40.0x9");
        assertThat(fechas(leer(socio, ruta + "?antesDe=2026-12-04"))).containsExactly("2026-12-03", "2026-12-01");
        assertThat(fechas(leer(socio, ruta + "?limite=1"))).containsExactly("2026-12-04");
        assertThat(fechas(leer(socio, ruta + "?antesDe=2026-12-04&limite=1"))).containsExactly("2026-12-03");
        assertThat(leer(socio, "/ejercicios/99999999999/series")).isEmpty();
        mvc.perform(get("/api/entrenamientos" + ruta + "?antesDe=ayer").header("Authorization", socio.autorizacion()))
                .andExpect(status().isBadRequest());
    }

    @Test
    void elLimiteEsDiezSiNoSeDiceYCincuentaComoMaximo() throws Exception {
        for (int i = 0; i < 52; i++) {
            entrenar(LocalDate.of(2026, 10, 1).plusDays(i).toString(), rutina, press, "40x10");
        }
        String ruta = "/ejercicios/" + press + "/series";
        assertThat(leer(socio, ruta)).hasSize(10);
        assertThat(leer(socio, ruta + "?limite=1000")).hasSize(50);
        assertThat(leer(socio, ruta + "?limite=0")).hasSize(1);
    }

    // --- Rutina editada ---

    @Test
    void editarLaRutinaConservaLasSeriesLaUltimaVezYElRecord() throws Exception {
        entrenar("2026-12-01", rutina, press, "45x6");
        entrenar("2026-12-08", rutina, press, "40x10");
        JsonNode antes = leer(socio, "/resumen");

        TenantContext.setTenant(gimnasioA);
        rutinaService.actualizarRutina(rutina, edicion(press), null);
        assertThat(leer(socio, "/resumen")).isEqualTo(antes);

        // Lo quita y después lo vuelve a poner: el historial no se fue.
        TenantContext.setTenant(gimnasioA);
        rutinaService.actualizarRutina(rutina, edicion(remo), null);
        assertThat(leer(socio, "/resumen").get("ejercicios")).isEmpty();
        assertThat(leer(socio, "/ejercicios/" + press + "/series")).hasSize(2);
        TenantContext.setTenant(gimnasioA);
        rutinaService.actualizarRutina(rutina, edicion(remo, press), null);
        assertThat(leer(socio, "/resumen")).isEqualTo(antes);
    }

    @Test
    void elPersonalNoLee() throws Exception {
        for (String rol : List.of("ROLE_ADMIN", "ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR", "ROLE_SUPERADMIN")) {
            Cuenta personal = crearCuentaEn(gimnasioA, rol);
            for (String ruta : List.of("/resumen", "/ejercicios/" + press + "/series")) {
                mvc.perform(get("/api/entrenamientos" + ruta).header("Authorization", personal.autorizacion()))
                        .andExpect(status().isForbidden());
            }
        }
        mvc.perform(get("/api/entrenamientos/resumen")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/entrenamientos/ejercicios/" + press + "/series")).andExpect(status().isUnauthorized());
    }

    private static List<String> fechas(JsonNode sesiones) {
        List<String> fechas = new ArrayList<>();
        sesiones.forEach(sesion -> fechas.add(sesion.get("fecha").asString()));
        return fechas;
    }

    private static RutinaRequest edicion(Long... ids) {
        RutinaRequest request = new RutinaRequest();
        request.setNombre("Editada");
        List<RutinaDetalleRequest> detalles = new ArrayList<>();
        for (Long id : ids) {
            RutinaDetalleRequest detalle = new RutinaDetalleRequest();
            detalle.setIdEjercicio(id);
            detalle.setSeries(4);
            detalle.setRepeticiones(8);
            detalles.add(detalle);
        }
        request.setDetalles(detalles);
        return request;
    }
}
