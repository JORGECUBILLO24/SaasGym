package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Ejercicio;
import ni.edu.uam.GimnasioAPI.models.SerieEntrenamiento;
import ni.edu.uam.GimnasioAPI.models.SesionEntrenamiento;
import ni.edu.uam.GimnasioAPI.repositories.EjercicioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SerieEntrenamientoRepository;
import ni.edu.uam.GimnasioAPI.repositories.SesionEntrenamientoRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Migración V25: tablas del registro de series y máquinas asistidas. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class EsquemaEntrenamientosIntegracionTest extends EntrenamientosPostgresBase {

    @Autowired private SesionEntrenamientoRepository sesiones;
    @Autowired private SerieEntrenamientoRepository series;
    @Autowired private EjercicioRepository catalogo;

    @Test
    void soloLasOchoMaquinasAsistidasQuedanMarcadas() {
        assertThat(jdbc.queryForList("SELECT codigo FROM ejercicios WHERE peso_es_asistencia ORDER BY codigo", String.class))
                .containsExactly("0009", "0015", "0017", "0019", "0572", "1431", "1432", "2364");
        Long asistido = jdbc.queryForObject("SELECT id FROM ejercicios WHERE codigo = '0017'", Long.class);
        assertThat(catalogo.findById(asistido)).get().extracting(Ejercicio::isPesoEsAsistencia).isEqualTo(true);
        assertThat(catalogo.findById(ejercicios.get(0))).get().extracting(Ejercicio::isPesoEsAsistencia).isEqualTo(false);
    }

    @Test
    void lasEntidadesLeenLoGuardadoYElFiltroDeGimnasioLasSepara() {
        Cuenta socio = crearSocio(gimnasioA);
        UUID rutina = crearRutina(socio, "Pecho", 3, ejercicios.get(0));
        UUID sesion = insertarSesion(socio, rutina);
        UUID serie = insertarSerie(socio, sesion, 1, "42.50", 10, 1);

        TenantContext.setTenant(gimnasioA);
        SesionEntrenamiento leida = sesiones.findById(sesion).orElseThrow();
        assertThat(leida.getSocioId()).isEqualTo(socio.id());
        assertThat(leida.getRutinaId()).isEqualTo(rutina);
        assertThat(leida.getFecha()).isEqualTo(LocalDate.of(2026, 12, 21));
        assertThat(leida.getIniciadaEn()).isEqualTo(Instant.parse("2026-12-22T01:58:00Z"));
        SerieEntrenamiento suya = series.findById(serie).orElseThrow();
        assertThat(suya.getPesoKg()).isEqualTo(new BigDecimal("42.50"));
        assertThat(suya.getEjercicioId()).isEqualTo(ejercicios.get(0));
        assertThat(suya.isEliminada()).isFalse();

        TenantContext.setTenant(crearGimnasio());
        assertThat(sesiones.findById(sesion)).isEmpty();
        assertThat(series.findById(serie)).isEmpty();
    }

    @Test
    void borrarLaRutinaDejaLaSesionConSuNombreYBorrarAlSocioSeLlevaTodo() {
        Cuenta socio = crearSocio(gimnasioA);
        UUID rutina = crearRutina(socio, "Pecho", 3, ejercicios.get(0));
        UUID sesion = insertarSesion(socio, rutina);
        UUID serie = insertarSerie(socio, sesion, 1, "40", 10, 1);

        jdbc.update("DELETE FROM rutinas WHERE id = ?", rutina);
        assertThat(jdbc.queryForMap("SELECT rutina_id, rutina_nombre FROM sesiones_entrenamiento WHERE id = ?", sesion))
                .containsEntry("rutina_id", null).containsEntry("rutina_nombre", "Pecho");
        assertThat(contar("series_entrenamiento", serie)).isEqualTo(1);

        jdbc.update("DELETE FROM socios WHERE usuario_id = ?", socio.id());
        assertThat(contar("sesiones_entrenamiento", sesion)).isZero();
        assertThat(contar("series_entrenamiento", serie)).isZero();
    }

    @ParameterizedTest
    @CsvSource({"0,40,10,1", "51,40,10,1", "1,-0.01,10,1", "1,1000.01,10,1", "1,40,0,1", "1,40,501,1", "1,40,10,0"})
    void laBaseTampocoAceptaValoresFueraDeRango(int numero, String peso, int repeticiones, int revision) {
        Cuenta socio = crearSocio(gimnasioA);
        UUID sesion = insertarSesion(socio, null);
        assertThatThrownBy(() -> insertarSerie(socio, sesion, numero, peso, repeticiones, revision))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private int contar(String tabla, UUID id) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + tabla + " WHERE id = ?", Integer.class, id);
    }

    private UUID insertarSesion(Cuenta socio, UUID rutina) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO sesiones_entrenamiento (id, gimnasio_id, socio_id, rutina_id, rutina_nombre, iniciada_en, fecha, creada_en) "
                        + "VALUES (?, ?, ?, ?, 'Pecho', '2026-12-22T01:58:00Z', '2026-12-21', now())",
                id, socio.gimnasioId(), socio.id(), rutina);
        return id;
    }

    private UUID insertarSerie(Cuenta socio, UUID sesion, int numero, String peso, int repeticiones, int revision) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO series_entrenamiento (id, gimnasio_id, socio_id, sesion_id, ejercicio_id, numero, peso_kg, "
                        + "repeticiones, realizada_en, revision, eliminada, registrada_en, actualizada_en) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, now(), ?, FALSE, now(), now())",
                id, socio.gimnasioId(), socio.id(), sesion, ejercicios.get(0), numero, new BigDecimal(peso), repeticiones, revision);
        return id;
    }
}
