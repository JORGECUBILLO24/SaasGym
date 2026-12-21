package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Subir series: contrato, reintentos, correcciones, borrados y fechas. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class SincronizarEntrenamientosIntegracionTest extends EntrenamientosPostgresBase {

    private static final Instant INICIO = Instant.parse("2026-12-22T01:58:00Z");
    private static final Instant ENVIO = Instant.parse("2026-12-22T02:41:07Z");

    private void sonLas(Instant instante) {
        FechaNegocio.usarReloj(Clock.fixed(instante, ZoneId.of("America/Managua")));
    }

    private String fechaDe(UUID sesion) {
        return jdbc.queryForObject("SELECT fecha::text FROM sesiones_entrenamiento WHERE id = ?", String.class, sesion);
    }

    // --- Contrato ---

    @Test
    void elEjemploDelPlanGuardaLaBuenaYRechazaLaMalaConSuMotivo() throws Exception {
        sonLas(ENVIO);
        Cuenta socio = crearSocio(gimnasioA);
        Long press = ejercicios.get(0);
        UUID rutina = crearRutina(socio, "Pecho", 3, press);
        UUID sesion = UUID.randomUUID(), buena = UUID.randomUUID(), mala = UUID.randomUUID();
        String cuerpo = """
                {"socioId": "%s", "enviadoEn": "2026-12-22T02:41:07Z",
                 "sesiones": [{"id": "%s", "rutinaId": "%s", "iniciadaEn": "2026-12-22T01:58:00Z", "series": [
                   {"id": "%s", "ejercicioId": %d, "numero": 1, "pesoKg": 40.00, "repeticiones": 10,
                    "realizadaEn": "2026-12-22T01:58:00Z", "revision": 1, "eliminada": false},
                   {"id": "%s", "ejercicioId": %d, "numero": 2, "pesoKg": 42.50, "repeticiones": 0,
                    "realizadaEn": "2026-12-22T02:01:10Z", "revision": 1, "eliminada": false}]}]}
                """.formatted(socio.id(), sesion, rutina, buena, press, mala, press);

        enviar(socio, cuerpo).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", containsString("no-store")))
                .andExpect(jsonPath("$.sesiones.length()").value(1))
                .andExpect(jsonPath("$.sesiones[0].id").value(sesion.toString()))
                // Las 01:58 UTC del 22 son las 7:58 p. m. del 21 en Managua.
                .andExpect(jsonPath("$.sesiones[0].fecha").value("2026-12-21"))
                .andExpect(jsonPath("$.series.length()").value(2))
                .andExpect(jsonPath("$.series[0].id").value(buena.toString()))
                .andExpect(jsonPath("$.series[0].estado").value("GUARDADA"))
                .andExpect(jsonPath("$.series[0].codigo").doesNotExist())
                .andExpect(jsonPath("$.series[0].serie").doesNotExist())
                .andExpect(jsonPath("$.series[1].id").value(mala.toString()))
                .andExpect(jsonPath("$.series[1].estado").value("RECHAZADA"))
                .andExpect(jsonPath("$.series[1].codigo").value("VALIDACION"))
                .andExpect(jsonPath("$.series[1].mensaje").value("Las repeticiones van de 1 a 500."));

        assertThat(filas("series_entrenamiento", socio)).isEqualTo(1);
        Map<String, Object> fila = jdbc.queryForMap("SELECT gimnasio_id, rutina_id, rutina_nombre FROM sesiones_entrenamiento WHERE id = ?", sesion);
        assertThat(fila).containsEntry("gimnasio_id", gimnasioA).containsEntry("rutina_id", rutina)
                .containsEntry("rutina_nombre", "Pecho");
        assertThat(jdbc.queryForObject("SELECT realizada_en = '2026-12-22T01:58:00Z' AND gimnasio_id = ? AND sesion_id = ? "
                + "FROM series_entrenamiento WHERE id = ?", Boolean.class, gimnasioA, sesion, buena)).isTrue();
    }

    @Test
    void unaSerieMalaEntreNueveBuenasNoFrenaALasDemas() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        List<Map<String, Object>> series = new ArrayList<>();
        IntStream.rangeClosed(1, 10).forEach(n -> series.add(serie(UUID.randomUUID(), ejercicios.get(0), n, "40", 10, 1)));
        series.set(4, con(series.get(4), "pesoKg", 1000.01));

        JsonNode respuesta = sincronizar(socio, envio(socio, sesion(UUID.randomUUID(), null, FechaNegocio.instante(), series)));

        assertThat(estados(respuesta)).containsExactly("GUARDADA", "GUARDADA", "GUARDADA", "GUARDADA", "RECHAZADA",
                "GUARDADA", "GUARDADA", "GUARDADA", "GUARDADA", "GUARDADA");
        assertThat(filas("series_entrenamiento", socio)).isEqualTo(9);
    }

    @Test
    void unEjercicioQueNoExisteOLaHoraDeInicioFaltanteSoloAfectanASusSeries() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        Map<String, Object> inventado = serie(UUID.randomUUID(), 99_999_999_999L, 1, "40", 10, 1);
        Map<String, Object> sinEjercicio = con(serie(UUID.randomUUID(), null, 1, "40", 10, 1), "ejercicioId", null);
        Map<String, Object> buena = serie(UUID.randomUUID(), ejercicios.get(0), 1, "40", 10, 1);
        Map<String, Object> deSesionSinHora = serie(UUID.randomUUID(), ejercicios.get(0), 1, "40", 10, 1);

        JsonNode respuesta = sincronizar(socio, envio(socio,
                sesion(UUID.randomUUID(), null, FechaNegocio.instante(), List.of(inventado, sinEjercicio, buena)),
                sesion(UUID.randomUUID(), null, null, List.of(deSesionSinHora))));

        assertThat(estados(respuesta)).containsExactly("RECHAZADA", "RECHAZADA", "GUARDADA", "RECHAZADA");
        assertThat(respuesta.get("series").get(0).get("mensaje").asString()).isEqualTo("Ese ejercicio no existe.");
        assertThat(respuesta.get("sesiones")).hasSize(1);
    }

    @Test
    void unaSesionSinNingunaSerieAceptadaNoSeCrea() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        JsonNode respuesta = sincronizar(socio, envio(socio,
                sesion(UUID.randomUUID(), null, FechaNegocio.instante(), List.of()),
                sesion(UUID.randomUUID(), null, FechaNegocio.instante(),
                        List.of(serie(UUID.randomUUID(), ejercicios.get(0), 51, "40", 10, 1)))));

        assertThat(respuesta.get("sesiones")).isEmpty();
        assertThat(filas("sesiones_entrenamiento", socio)).isZero();
    }

    @Test
    void elPesoSeGuardaConDosDecimales() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        UUID serie = UUID.randomUUID();
        sincronizar(socio, envio(socio, UUID.randomUUID(), null, serie(serie, ejercicios.get(0), 1, "20.411657", 10, 1)));
        assertThat(enBase(serie)).isEqualTo("20.41 x 10 r1");
    }

    @Test
    void doscientasSeriesEntranYDoscientasUnaNo() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        List<Map<String, Object>> series = new ArrayList<>();
        IntStream.range(0, 200).forEach(n -> series.add(serie(UUID.randomUUID(), ejercicios.get(0), n % 50 + 1, "40", 10, 1)));
        Map<String, Object> justo = envio(socio, sesion(UUID.randomUUID(), null, FechaNegocio.instante(), series));
        Map<String, Object> deMas = envio(socio,
                sesion(UUID.randomUUID(), null, FechaNegocio.instante(), series),
                sesion(UUID.randomUUID(), null, FechaNegocio.instante(), List.of(serie(UUID.randomUUID(), ejercicios.get(0), 1, "40", 10, 1))));

        enviar(socio, deMas).andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("REGLA_NEGOCIO"));
        assertThat(filas("series_entrenamiento", socio)).isZero();
        sincronizar(socio, justo);
        assertThat(filas("series_entrenamiento", socio)).isEqualTo(200);
    }

    @Test
    void unEnvioIncompletoOConElJsonRotoRespondeCuatrocientos() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        Map<String, Object> bueno = envio(socio, UUID.randomUUID(), null, serie(UUID.randomUUID(), ejercicios.get(0), 1, "40", 10, 1));

        enviar(socio, "{\"socioId\":").andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("SOLICITUD_INVALIDA"));
        for (Object malo : List.of(con(bueno, "enviadoEn", null), con(bueno, "enviadoEn", "+999999999-12-31T23:59:59Z"),
                con(bueno, "sesiones", null), "{\"socioId\":\"" + socio.id() + "\",\"enviadoEn\":\"2026-12-22T02:41:07Z\",\"sesiones\":[null]}",
                envio(socio, (UUID) null, null, serie(UUID.randomUUID(), ejercicios.get(0), 1, "40", 10, 1)),
                envio(socio, UUID.randomUUID(), null, serie(null, ejercicios.get(0), 1, "40", 10, 1)))) {
            enviar(socio, malo).andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("REGLA_NEGOCIO"));
        }
        assertThat(filas("sesiones_entrenamiento", socio)).isZero();
    }

    // --- Quién puede ---

    @Test
    void sinSesionNoEntraYElPersonalTampoco() throws Exception {
        mvc.perform(post("/api/entrenamientos/sincronizar").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        for (String rol : List.of("ROLE_ADMIN", "ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR", "ROLE_SUPERADMIN")) {
            enviar(crearCuentaEn(gimnasioA, rol), "{}").andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
        }
    }

    @Test
    void conClaveTemporalNoSeGuardaNada() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        jdbc.update("UPDATE usuarios SET debe_cambiar_password = TRUE WHERE id = ?", socio.id());
        enviar(socio, envio(socio, UUID.randomUUID(), null, serie(UUID.randomUUID(), ejercicios.get(0), 1, "40", 10, 1)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("CAMBIO_PASSWORD_REQUERIDO"));
        assertThat(filas("series_entrenamiento", socio)).isZero();
    }

    // --- Reintentos, correcciones y borrados ---

    @Test
    void elMismoEnvioDosVecesNoDuplica() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        UUID sesion = UUID.randomUUID();
        Map<String, Object> envio = envio(socio, sesion, null,
                serie(UUID.randomUUID(), ejercicios.get(0), 1, "20.411657", 10, 1),
                serie(UUID.randomUUID(), ejercicios.get(0), 2, "40", 8, 1));

        assertThat(estados(sincronizar(socio, envio))).containsExactly("GUARDADA", "GUARDADA");
        JsonNode segunda = sincronizar(socio, envio);

        assertThat(estados(segunda)).containsExactly("YA_ESTABA", "YA_ESTABA");
        assertThat(segunda.get("sesiones").get(0).get("fecha").asString()).isEqualTo(fechaDe(sesion));
        assertThat(filas("series_entrenamiento", socio)).isEqualTo(2);
        assertThat(filas("sesiones_entrenamiento", socio)).isEqualTo(1);
    }

    @Test
    void corregirCambiaElValorYLaPrimeraVersionAtrasadaSeIgnora() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        UUID sesion = UUID.randomUUID(), id = UUID.randomUUID();
        Map<String, Object> primera = serie(id, ejercicios.get(0), 1, "400", 10, 1);
        Map<String, Object> corregida = serie(id, ejercicios.get(0), 1, "40", 10, 2);

        // La revisión 2 llega antes que la 1.
        assertThat(estados(sincronizar(socio, envio(socio, sesion, null, corregida)))).containsExactly("GUARDADA");
        JsonNode atrasada = sincronizar(socio, envio(socio, sesion, null, primera));

        assertThat(estados(atrasada)).containsExactly("DESACTUALIZADA");
        assertThat(atrasada.get("series").get(0).get("serie").get("revision").asInt()).isEqualTo(2);
        assertThat(enBase(id)).isEqualTo("40.00 x 10 r2");

        assertThat(estados(sincronizar(socio, envio(socio, sesion, null, serie(id, ejercicios.get(0), 1, "42.5", 9, 3)))))
                .containsExactly("GUARDADA");
        assertThat(enBase(id)).isEqualTo("42.50 x 9 r3");
        assertThat(filas("series_entrenamiento", socio)).isEqualTo(1);
    }

    @Test
    void borrarDejaLaFilaYLaCreacionAtrasadaNoLaRevive() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        UUID sesion = UUID.randomUUID(), id = UUID.randomUUID();
        Map<String, Object> creada = serie(id, ejercicios.get(0), 1, "40", 10, 1);
        Map<String, Object> borrada = con(serie(id, ejercicios.get(0), 1, "40", 10, 2), "eliminada", true);

        // El borrado llega sin que el servidor haya visto nunca la serie.
        assertThat(estados(sincronizar(socio, envio(socio, sesion, null, borrada)))).containsExactly("GUARDADA");
        JsonNode atrasada = sincronizar(socio, envio(socio, sesion, null, creada));

        assertThat(estados(atrasada)).containsExactly("DESACTUALIZADA");
        assertThat(atrasada.get("series").get(0).get("serie").get("eliminada").asBoolean()).isTrue();
        assertThat(enBase(id)).isEqualTo("40.00 x 10 r2 *");
        assertThat(estados(sincronizar(socio, envio(socio, sesion, null, borrada)))).containsExactly("YA_ESTABA");

        // "Deshacer" es otra revisión.
        sincronizar(socio, envio(socio, sesion, null, serie(id, ejercicios.get(0), 1, "40", 10, 3)));
        assertThat(enBase(id)).isEqualTo("40.00 x 10 r3");
    }

    @Test
    void dosCelularesCorrigenLaMismaSerieYElSegundoRecibeElValorGuardado() throws Exception {
        sonLas(ENVIO);
        Cuenta socio = crearSocio(gimnasioA);
        UUID sesion = UUID.randomUUID(), id = UUID.randomUUID();
        sincronizar(socio, envio(socio, sesion, null, con(serie(id, ejercicios.get(0), 1, "40", 10, 1), "realizadaEn", INICIO)));
        sincronizar(socio, envio(socio, sesion, null, con(serie(id, ejercicios.get(0), 1, "42.5", 8, 2), "realizadaEn", INICIO)));

        enviar(socio, envio(socio, sesion, null, con(serie(id, ejercicios.get(0), 1, "45", 6, 2), "realizadaEn", INICIO)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.series[0].estado").value("DESACTUALIZADA"))
                .andExpect(jsonPath("$.series[0].codigo").doesNotExist())
                .andExpect(jsonPath("$.series[0].serie.id").value(id.toString()))
                .andExpect(jsonPath("$.series[0].serie.ejercicioId").value(ejercicios.get(0)))
                .andExpect(jsonPath("$.series[0].serie.numero").value(1))
                .andExpect(jsonPath("$.series[0].serie.pesoKg").value(42.5))
                .andExpect(jsonPath("$.series[0].serie.repeticiones").value(8))
                .andExpect(jsonPath("$.series[0].serie.realizadaEn").value("2026-12-22T01:58:00Z"))
                .andExpect(jsonPath("$.series[0].serie.revision").value(2))
                .andExpect(jsonPath("$.series[0].serie.eliminada").value(false));
        assertThat(enBase(id)).isEqualTo("42.50 x 8 r2");
    }

    @Test
    void laMismaSerieDosVecesEnUnEnvioDejaLaRevisionMayor() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        UUID id = UUID.randomUUID();
        JsonNode respuesta = sincronizar(socio, envio(socio, UUID.randomUUID(), null,
                serie(id, ejercicios.get(0), 1, "40", 9, 2), serie(id, ejercicios.get(0), 1, "40", 10, 1)));
        assertThat(estados(respuesta)).containsExactly("GUARDADA", "GUARDADA");
        assertThat(enBase(id)).isEqualTo("40.00 x 9 r2");
    }

    @Test
    void unaCorreccionNoCambiaDeEjercicioNiDeSesion() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        UUID sesion = UUID.randomUUID(), id = UUID.randomUUID();
        sincronizar(socio, envio(socio, sesion, null, serie(id, ejercicios.get(0), 1, "40", 10, 1)));

        JsonNode otroEjercicio = sincronizar(socio, envio(socio, sesion, null, serie(id, ejercicios.get(1), 1, "40", 10, 2)));
        assertThat(estados(otroEjercicio)).containsExactly("RECHAZADA");
        assertThat(otroEjercicio.get("series").get(0).get("codigo").asString()).isEqualTo("VALIDACION");

        JsonNode otraSesion = sincronizar(socio, envio(socio, UUID.randomUUID(), null, serie(id, ejercicios.get(0), 1, "41", 10, 2)));
        assertThat(estados(otraSesion)).containsExactly("GUARDADA");
        assertThat(otraSesion.get("sesiones")).isEmpty();
        assertThat(jdbc.queryForList("SELECT id FROM sesiones_entrenamiento WHERE socio_id = ?", UUID.class, socio.id()))
                .containsExactly(sesion);
        assertThat(enBase(id)).isEqualTo("41.00 x 10 r2");
    }

    // --- Rutina ---

    @Test
    void unaRutinaInexistenteODeOtraPersonaSeGuardaSinRutinaYSinDecirlo() throws Exception {
        Cuenta socio = crearSocio(gimnasioA), otro = crearSocio(gimnasioA), deOtroGimnasio = crearSocio(crearGimnasio());
        for (UUID rutina : List.of(UUID.randomUUID(), crearRutina(otro, "De otro", 1, ejercicios.get(0)),
                crearRutina(deOtroGimnasio, "De otro gimnasio", 1, ejercicios.get(0)))) {
            UUID sesion = UUID.randomUUID();
            JsonNode respuesta = sincronizar(socio, envio(socio, sesion, rutina, serie(UUID.randomUUID(), ejercicios.get(0), 1, "40", 10, 1)));
            assertThat(estados(respuesta)).containsExactly("GUARDADA");
            assertThat(respuesta.toString()).doesNotContain("utina");
            assertThat(jdbc.queryForMap("SELECT rutina_id, rutina_nombre FROM sesiones_entrenamiento WHERE id = ?", sesion))
                    .containsEntry("rutina_id", null).containsEntry("rutina_nombre", null);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ejercicios_completados WHERE gimnasio_id = ?", Integer.class, gimnasioA)).isZero();
    }

    // --- Fechas ---

    @Test
    void siCruzaLaMedianocheTodoCuentaParaElDiaEnQueEmpezo() throws Exception {
        // Lunes 21, 11:40 p. m. en Managua; se sigue sumando el martes a las 12:20 a. m.
        sonLas(Instant.parse("2026-12-22T05:40:00Z"));
        Cuenta socio = crearSocio(gimnasioA);
        UUID sesion = UUID.randomUUID();
        Instant inicio = FechaNegocio.instante();
        sincronizar(socio, envio(socio, sesion(sesion, null, inicio, List.of(serie(UUID.randomUUID(), ejercicios.get(0), 1, "40", 10, 1)))));
        sonLas(Instant.parse("2026-12-22T06:20:00Z"));
        JsonNode martes = sincronizar(socio, envio(socio, sesion(sesion, null, inicio, List.of(serie(UUID.randomUUID(), ejercicios.get(0), 2, "40", 10, 1)))));

        assertThat(martes.get("sesiones").get(0).get("fecha").asString()).isEqualTo("2026-12-21");
        assertThat(filas("sesiones_entrenamiento", socio)).isEqualTo(1);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 7})
    void subirTardeConservaElDiaEnQueSeEntreno(int dias) throws Exception {
        sonLas(ENVIO.plus(Duration.ofDays(dias)));
        Cuenta socio = crearSocio(gimnasioA);
        UUID sesion = UUID.randomUUID();
        sincronizar(socio, envio(socio, sesion(sesion, null, INICIO, List.of(serie(UUID.randomUUID(), ejercicios.get(0), 1, "40", 10, 1)))));
        assertThat(fechaDe(sesion)).isEqualTo("2026-12-21");
    }

    @Test
    void elRelojAdelantadoUnDiaSeCorrigeYUnReintentoNoMueveLaFecha() throws Exception {
        sonLas(ENVIO);
        Cuenta socio = crearSocio(gimnasioA);
        UUID sesion = UUID.randomUUID(), id = UUID.randomUUID();
        Duration dia = Duration.ofDays(1);
        Map<String, Object> envio = envio(socio, sesion(sesion, null, INICIO.plus(dia),
                List.of(con(serie(id, ejercicios.get(0), 1, "40", 10, 1), "realizadaEn", INICIO.plus(dia)))));
        sincronizar(socio, con(envio, "enviadoEn", ENVIO.plus(dia)));
        assertThat(fechaDe(sesion)).isEqualTo("2026-12-21");
        String instante = "SELECT to_char(realizada_en AT TIME ZONE 'UTC', 'YYYY-MM-DD HH24:MI') FROM series_entrenamiento WHERE id = ?";
        assertThat(jdbc.queryForObject(instante, String.class, id)).isEqualTo("2026-12-22 01:58");

        // Se reintenta, y luego se corrige, con el reloj ya arreglado: la hora original no se toca.
        sonLas(ENVIO.plus(Duration.ofHours(5)));
        assertThat(estados(sincronizar(socio, con(envio, "enviadoEn", FechaNegocio.instante())))).containsExactly("YA_ESTABA");
        sincronizar(socio, envio(socio, sesion(sesion, null, INICIO.plus(dia),
                List.of(con(serie(id, ejercicios.get(0), 1, "41", 10, 2), "realizadaEn", INICIO.plus(dia))))));
        assertThat(fechaDe(sesion)).isEqualTo("2026-12-21");
        assertThat(jdbc.queryForObject(instante, String.class, id)).isEqualTo("2026-12-22 01:58");
        assertThat(enBase(id)).isEqualTo("41.00 x 10 r2");
    }
}
