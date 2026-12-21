package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SerieGuardada;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.EscrituraEntrenamientoRepository;
import ni.edu.uam.GimnasioAPI.repositories.SerieEntrenamientoRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Un socio no lee, corrige ni borra lo de otro aunque conozca sus ids, sea de su gimnasio o de
 * otro. El intruso manda siempre una revisión altísima: si algo lo dejara pasar, ganaría.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class AislamientoEntrenamientosIntegracionTest extends EntrenamientosPostgresBase {

    @Autowired private EscrituraEntrenamientoRepository escritura;
    @Autowired private SerieEntrenamientoRepository series;
    @Autowired private TransactionTemplate transaccion;

    private Cuenta ana;
    private UUID rutinaDeAna;
    private UUID sesionDeAna;
    private UUID serieDeAna;
    private Long press;

    @BeforeEach
    void anaYaEntreno() throws Exception {
        press = ejercicios.get(0);
        ana = crearSocio(gimnasioA);
        rutinaDeAna = crearRutina(ana, "Pecho", 1, press);
        sesionDeAna = UUID.randomUUID();
        serieDeAna = UUID.randomUUID();
        sincronizar(ana, envio(ana, sesionDeAna, rutinaDeAna, serie(serieDeAna, press, 1, "77.25", 7, 1)));
    }

    private Cuenta intruso(boolean delMismoGimnasio) {
        return crearSocio(delMismoGimnasio ? gimnasioA : crearGimnasio());
    }

    private List<Map<String, Object>> loDeAna() {
        return jdbc.queryForList("SELECT * FROM series_entrenamiento s JOIN sesiones_entrenamiento e ON e.id = s.sesion_id "
                + "WHERE s.socio_id = ? ORDER BY s.id", ana.id());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void otroSocioNoCorrigeNiBorraConElIdDeUnaSerieAjena(boolean delMismoGimnasio) throws Exception {
        Cuenta beto = intruso(delMismoGimnasio);
        List<Map<String, Object>> antes = loDeAna();

        for (boolean borrar : new boolean[]{false, true}) {
            JsonNode respuesta = sincronizar(beto, envio(beto, UUID.randomUUID(), null,
                    con(serie(serieDeAna, press, 1, "1", 1, 99), "eliminada", borrar)));
            assertThat(estados(respuesta)).containsExactly("RECHAZADA");
            assertThat(respuesta.get("series").get(0).get("codigo").asString()).isEqualTo("ID_NO_DISPONIBLE");
            assertThat(respuesta.toString()).doesNotContain("77.25").doesNotContain(ana.id().toString());
            assertThat(respuesta.get("sesiones")).isEmpty();
        }

        assertThat(loDeAna()).isEqualTo(antes);
        assertThat(filas("series_entrenamiento", beto)).isZero();
        assertThat(filas("sesiones_entrenamiento", beto)).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void otroSocioNoMeteSeriesEnUnaSesionAjena(boolean delMismoGimnasio) throws Exception {
        Cuenta beto = intruso(delMismoGimnasio);
        List<Map<String, Object>> antes = loDeAna();

        JsonNode respuesta = sincronizar(beto, envio(beto, sesionDeAna, null, serie(UUID.randomUUID(), press, 2, "50", 5, 1)));

        assertThat(estados(respuesta)).containsExactly("RECHAZADA");
        assertThat(respuesta.get("series").get(0).get("codigo").asString()).isEqualTo("ID_NO_DISPONIBLE");
        // Cambiar solo el id de la serie no serviría: el ocupado es el de la sesión.
        assertThat(respuesta.get("series").get(0).get("mensaje").asString()).contains("sesión");
        assertThat(respuesta.get("sesiones")).isEmpty();
        assertThat(loDeAna()).isEqualTo(antes);
        assertThat(filas("series_entrenamiento", beto)).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void conElSocioIdDeOtraPersonaSeRechazaTodo(boolean delMismoGimnasio) throws Exception {
        Cuenta beto = intruso(delMismoGimnasio);
        UUID nueva = UUID.randomUUID();
        List<Map<String, Object>> antes = loDeAna();

        // El celular de Ana con la sesión de Beto.
        enviar(beto, envio(ana, sesionDeAna, null, serie(nueva, press, 2, "50", 5, 1), serie(serieDeAna, press, 1, "1", 1, 99)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SESION_DE_OTRO_SOCIO"));

        assertThat(loDeAna()).isEqualTo(antes);
        assertThat(filas("series_entrenamiento", beto)).isZero();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void otroSocioNoLeeLaUltimaVezElRecordNiElHistorial(boolean delMismoGimnasio) throws Exception {
        assertThat(leer(ana, "/resumen").get("ejercicios")).hasSize(1);
        assertThat(leer(ana, "/ejercicios/" + press + "/series")).hasSize(1);

        Cuenta beto = intruso(delMismoGimnasio);
        // Tiene el mismo ejercicio en su rutina: solo falta el historial, que es de Ana.
        crearRutina(beto, "Pecho", 3, press);

        assertThat(leer(beto, "/resumen").get("ejercicios")).isEmpty();
        assertThat(leer(beto, "/ejercicios/" + press + "/series")).isEmpty();
    }

    /** El SQL nativo no pasa por @TenantId: tiene que exigir el gimnasio y el socio por su cuenta. */
    @Test
    void elSqlNativoExigeElGimnasioYElSocioALaVez() {
        List<Map<String, Object>> antes = loDeAna();
        assertThat(series.ultimasSesiones(gimnasioA, ana.id())).hasSize(1);
        assertThat(series.records(gimnasioA, ana.id())).hasSize(1);
        Cuenta deOtroGimnasio = crearSocio(crearGimnasio()), delMismo = crearSocio(gimnasioA);
        Instant ahora = FechaNegocio.instante();
        SerieGuardada cambio = new SerieGuardada(serieDeAna, press, 1, new BigDecimal("1.00"), 1, ahora, 99, true);
        UUID sesionVacia = UUID.randomUUID();
        LocalDate hoy = FechaNegocio.hoy();
        // Ana desmarca su ejercicio: si alguien pudiera marcarlo por ella, volvería a aparecer.
        jdbc.update("DELETE FROM ejercicios_completados WHERE rutina_id = ?", rutinaDeAna);
        transaccion.executeWithoutResult(t -> escritura.crearSesion(socio(ana.id(), gimnasioA), sesionVacia, null, ahora, FechaNegocio.hoy(), ahora));

        for (Socio falso : List.of(socio(ana.id(), deOtroGimnasio.gimnasioId()), socio(delMismo.id(), gimnasioA),
                socio(deOtroGimnasio.id(), deOtroGimnasio.gimnasioId()))) {
            assertThat(series.ultimasSesiones(falso.getGimnasioId(), falso.getUsuarioId())).isEmpty();
            assertThat(series.records(falso.getGimnasioId(), falso.getUsuarioId())).isEmpty();
            assertThat(escritura.buscarSesion(falso, sesionDeAna)).isEmpty();
            assertThat(escritura.buscarSerie(falso, serieDeAna)).isEmpty();
            assertThat(escritura.guardarSerie(falso, sesionDeAna, cambio, ahora)).isEmpty();
            assertThat(escritura.borrarSesionSiEstaVacia(falso, sesionVacia)).isFalse();
            escritura.marcarSiSeCompleto(falso, rutinaDeAna, press, hoy, List.of(serieDeAna));
            assertThat(completadosDeAna()).isZero();
        }
        escritura.marcarSiSeCompleto(socio(ana.id(), gimnasioA), rutinaDeAna, press, hoy, List.of(serieDeAna));
        assertThat(completadosDeAna()).isEqualTo(1);
        assertThat(loDeAna()).isEqualTo(antes);
        assertThat(escritura.borrarSesionSiEstaVacia(socio(ana.id(), gimnasioA), sesionVacia)).isTrue();
    }

    private int completadosDeAna() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ejercicios_completados WHERE rutina_id = ?", Integer.class, rutinaDeAna);
    }

    private static Socio socio(UUID id, UUID gimnasio) {
        Socio socio = new Socio();
        socio.setUsuarioId(id);
        socio.setGimnasioId(gimnasio);
        return socio;
    }
}
