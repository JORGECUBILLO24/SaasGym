package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.MediaType;
import tools.jackson.databind.JsonNode;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El ejercicio se marca solo al llegar a las series planeadas, y nunca se desmarca solo. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class MarcaAutomaticaIntegracionTest extends EntrenamientosPostgresBase {

    private Cuenta socio;
    private Long press;
    private UUID rutina;
    private UUID sesion;

    @BeforeEach
    void preparar() {
        socio = crearSocio(gimnasioA);
        press = ejercicios.get(0);
        rutina = crearRutina(socio, "Pecho", 3, press, ejercicios.get(1));
        sesion = UUID.randomUUID();
    }

    private Map<String, Object> hecha(int numero) {
        return serie(UUID.randomUUID(), press, numero, "40", 10, 1);
    }

    private List<String> marcados() {
        return jdbc.queryForList("SELECT ejercicio_id || '@' || fecha FROM ejercicios_completados WHERE rutina_id = ? ORDER BY 1",
                String.class, rutina);
    }

    private void checkManual(boolean completado) throws Exception {
        mvc.perform(post("/api/rutinas/" + rutina + "/ejercicios/" + press + "/completar")
                .header("Authorization", socio.autorizacion()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"completado\":" + completado + "}")).andExpect(status().isOk());
    }

    @Test
    void seMarcaAlLlegarALasSeriesPlaneadasYCuentaEnElAvance() throws Exception {
        sincronizar(socio, envio(socio, sesion, rutina, hecha(1), hecha(2)));
        assertThat(marcados()).isEmpty();
        sincronizar(socio, envio(socio, sesion, rutina, hecha(3)));
        assertThat(marcados()).containsExactly(press + "@" + FechaNegocio.hoy());
        assertThat(jdbc.queryForList("SELECT gimnasio_id FROM ejercicios_completados WHERE rutina_id = ?", UUID.class, rutina))
                .containsExactly(gimnasioA);

        JsonNode leida = json.readTree(mvc.perform(get("/api/operacion/socio/" + socio.id() + "/rutinas")
                .header("Authorization", socio.autorizacion())).andReturn().getResponse().getContentAsString()).get(0);
        assertThat(leida.get("completadosSemana").asInt()).isEqualTo(1);
        assertThat(leida.get("planificadosSemana").asInt()).isEqualTo(2);
    }

    @Test
    void siLaRutinaNoDiceCuantasSeriesBastaUna() throws Exception {
        rutina = crearRutina(socio, "Libre", null, press);
        sincronizar(socio, envio(socio, sesion, rutina, hecha(1)));
        assertThat(marcados()).hasSize(1);
    }

    @Test
    void unReintentoNoVuelveAMarcarLoQueElSocioDesmarco() throws Exception {
        Map<String, Object> envio = envio(socio, sesion, rutina, hecha(1), hecha(2), hecha(3));
        sincronizar(socio, envio);
        assertThat(marcados()).hasSize(1);
        checkManual(false);

        sincronizar(socio, envio);
        assertThat(marcados()).isEmpty();
        // Una serie extra tampoco: ya había llegado a las planeadas.
        sincronizar(socio, envio(socio, sesion, rutina, hecha(4)));
        assertThat(marcados()).isEmpty();
    }

    @Test
    void borrarUnaSerieNoDesmarcaYCorregirNoMarca() throws Exception {
        UUID tercera = UUID.randomUUID();
        sincronizar(socio, envio(socio, sesion, rutina, hecha(1), hecha(2), serie(tercera, press, 3, "40", 10, 1)));
        sincronizar(socio, envio(socio, sesion, rutina, con(serie(tercera, press, 3, "40", 10, 2), "eliminada", true)));
        assertThat(marcados()).hasSize(1);
        checkManual(false);
        sincronizar(socio, envio(socio, sesion, rutina, serie(tercera, press, 3, "40", 10, 3)));
        assertThat(marcados()).isEmpty();
    }

    /** "Deshacer" se subió antes de que el servidor viera la serie: para él, revivirla es la primera vez. */
    @Test
    void laSerieQueLlegoBorradaMarcaCuandoSeVuelveAGuardarPeroSoloLaPrimeraVez() throws Exception {
        UUID tercera = UUID.randomUUID();
        sincronizar(socio, envio(socio, sesion, rutina, hecha(1), hecha(2)));
        sincronizar(socio, envio(socio, sesion, rutina, con(serie(tercera, press, 3, "400", 10, 2), "eliminada", true)));
        assertThat(marcados()).isEmpty();

        Map<String, Object> revivida = envio(socio, sesion, rutina, serie(tercera, press, 3, "40", 10, 3));
        sincronizar(socio, revivida);
        assertThat(marcados()).hasSize(1);

        checkManual(false);
        sincronizar(socio, revivida);
        sincronizar(socio, envio(socio, sesion, rutina, con(serie(tercera, press, 3, "40", 10, 4), "eliminada", true)));
        sincronizar(socio, envio(socio, sesion, rutina, serie(tercera, press, 3, "40", 10, 5)));
        assertThat(marcados()).isEmpty();
    }

    @Test
    void lasSeriesBorradasNoCuentan() throws Exception {
        sincronizar(socio, envio(socio, sesion, rutina, hecha(1), hecha(2), con(hecha(3), "eliminada", true)));
        assertThat(marcados()).isEmpty();
    }

    @Test
    void siYaEstabaMarcadoAManoNoSeDuplica() throws Exception {
        checkManual(true);
        sincronizar(socio, envio(socio, sesion, rutina, hecha(1), hecha(2), hecha(3)));
        assertThat(marcados()).hasSize(1);
    }

    @Test
    void dosCelularesSumanParaElMismoDiaYNoDuplicanElCompletado() throws Exception {
        sincronizar(socio, envio(socio, UUID.randomUUID(), rutina, hecha(1), hecha(2)));
        sincronizar(socio, envio(socio, UUID.randomUUID(), rutina, hecha(1)));
        assertThat(filas("sesiones_entrenamiento", socio)).isEqualTo(2);
        assertThat(marcados()).hasSize(1);
        sincronizar(socio, envio(socio, UUID.randomUUID(), rutina, hecha(1), hecha(2), hecha(3)));
        assertThat(marcados()).hasSize(1);
    }

    /** Cada envío trae una parte: si contaran a la vez, ninguno vería las tres. */
    @RepeatedTest(10)
    void dosPartesDelEntrenamientoALaVezTambienLoMarcan() throws Exception {
        sincronizar(socio, envio(socio, sesion, rutina, hecha(1)));
        ConcurrenciaEntrenamientosIntegracionTest.aLaVez(
                () -> sincronizar(socio, envio(socio, sesion, rutina, hecha(2))),
                () -> sincronizar(socio, envio(socio, sesion, rutina, hecha(3))));
        assertThat(marcados()).hasSize(1);
    }

    @Test
    void seMarcaElDiaEnQueSeEntrenoAunqueSeSubaUnaSemanaDespues() throws Exception {
        ZoneId managua = ZoneId.of("America/Managua");
        Instant lunesDeNoche = LocalDate.parse("2026-12-14").atTime(23, 40).atZone(managua).toInstant();
        FechaNegocio.usarReloj(Clock.fixed(LocalDate.parse("2026-12-21").atTime(8, 0).atZone(managua).toInstant(), managua));
        sincronizar(socio, envio(socio, sesion(sesion, rutina, lunesDeNoche, List.of(hecha(1), hecha(2), hecha(3)))));
        assertThat(marcados()).containsExactly(press + "@2026-12-14");
    }

    @Test
    void unEjercicioQueYaNoEstaEnLaRutinaSeGuardaPeroNoSeMarca() throws Exception {
        Long quitado = ejercicios.get(2);
        JsonNode respuesta = sincronizar(socio, envio(socio, sesion, rutina, serie(UUID.randomUUID(), quitado, 1, "40", 10, 1),
                serie(UUID.randomUUID(), quitado, 2, "40", 10, 1), serie(UUID.randomUUID(), quitado, 3, "40", 10, 1)));
        assertThat(estados(respuesta)).containsOnly("GUARDADA");
        assertThat(marcados()).isEmpty();
    }

    @Test
    void variosEjerciciosEnUnEnvioSeMarcanCadaUnoPorSuCuenta() throws Exception {
        Long remo = ejercicios.get(1);
        sincronizar(socio, envio(socio, sesion, rutina, hecha(1), hecha(2), hecha(3),
                serie(UUID.randomUUID(), remo, 1, "30", 10, 1), serie(UUID.randomUUID(), remo, 2, "30", 10, 1)));
        assertThat(marcados()).containsExactly(press + "@" + FechaNegocio.hoy());
    }

    @Test
    void laRutinaDelSocioDiceElEquipoYSiElPesoEsAsistencia() throws Exception {
        Long asistida = jdbc.queryForObject("SELECT id FROM ejercicios WHERE codigo = '0017'", Long.class);
        Cuenta otro = crearSocio(gimnasioA);
        crearRutina(otro, "Espalda", 3, press, asistida);
        JsonNode suya = json.readTree(mvc.perform(get("/api/operacion/socio/" + otro.id() + "/rutinas")
                        .header("Authorization", otro.autorizacion())).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8)).get(0);
        for (JsonNode ejercicio : suya.get("ejercicios")) {
            long id = ejercicio.get("ejercicioId").asLong();
            assertThat(ejercicio.get("pesoEsAsistencia").asBoolean()).isEqualTo(id == asistida);
            assertThat(ejercicio.get("equipo").asString()).isEqualTo(
                    jdbc.queryForObject("SELECT equipo FROM ejercicios WHERE id = ?", String.class, id));
        }
        assertThat(suya.get("ejercicios")).hasSize(2);
    }
}
