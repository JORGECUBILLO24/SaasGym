package ni.edu.uam.GimnasioAPI.integracion;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** La V35 le da llave propia a cada renglón de la rutina sin perder ni cambiar los que ya había. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class MigracionVariosDiasIntegracionTest {

    private final String esquema = "v35_" + UUID.randomUUID().toString().replace("-", "");
    private JdbcTemplate raiz;
    private JdbcTemplate jdbc;

    @BeforeEach
    void preparar() {
        raiz = conexion("");
        raiz.execute("CREATE EXTENSION IF NOT EXISTS \"uuid-ossp\" SCHEMA public");
        raiz.execute("CREATE SCHEMA " + esquema);
        jdbc = conexion(esquema + ",public");
    }

    @AfterEach
    void limpiar() {
        raiz.execute("DROP SCHEMA IF EXISTS " + esquema + " CASCADE");
    }

    @Test
    void conservaLasRutinasQueYaExistianYPermiteRepetirEnOtroDia() {
        flyway().target("34").load().migrate();
        UUID gimnasio = jdbc.queryForObject("SELECT id FROM gimnasios WHERE slug = 'spartan-gym'", UUID.class);
        UUID socio = cuenta(gimnasio, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Ana', 'Prueba')", socio, gimnasio);
        UUID entrenador = cuenta(gimnasio, "ROLE_ENTRENADOR");
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Luis', 'Prueba')", entrenador, gimnasio);
        UUID rutina = UUID.randomUUID();
        jdbc.update("INSERT INTO rutinas (id, gimnasio_id, socio_id, entrenador_id, nombre) VALUES (?, ?, ?, ?, 'Base')",
                rutina, gimnasio, socio, entrenador);
        List<Long> ejercicios = jdbc.queryForList("SELECT id FROM ejercicios ORDER BY id LIMIT 2", Long.class);
        // Una fila de antes de los días (sin dia_semana) y otra del lunes.
        renglon(gimnasio, rutina, ejercicios.get(0), null);
        renglon(gimnasio, rutina, ejercicios.get(1), 1);
        jdbc.update("INSERT INTO ejercicios_completados (gimnasio_id, rutina_id, ejercicio_id, fecha) VALUES (?, ?, ?, CURRENT_DATE)",
                gimnasio, rutina, ejercicios.get(1));
        List<String> antes = filas();
        String completados = "SELECT to_jsonb(c)::text FROM ejercicios_completados c ORDER BY id";
        List<String> completadosAntes = jdbc.queryForList(completados, String.class);

        flyway().load().migrate();

        assertThat(filas()).isEqualTo(antes);
        assertThat(jdbc.queryForList(completados, String.class)).isEqualTo(completadosAntes);
        assertThat(jdbc.queryForObject("SELECT COUNT(DISTINCT id) FROM detalle_rutinas", Integer.class)).isEqualTo(2);
        assertThat(jdbc.queryForList("SELECT gimnasio_id FROM detalle_rutinas", UUID.class)).containsOnly(gimnasio);

        renglon(gimnasio, rutina, ejercicios.get(1), 4);
        assertThatThrownBy(() -> renglon(gimnasio, rutina, ejercicios.get(1), 1)).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> renglon(gimnasio, rutina, ejercicios.get(0), null)).isInstanceOf(DataIntegrityViolationException.class);

        // Borrar la rutina sigue borrando sus renglones.
        jdbc.update("DELETE FROM rutinas WHERE id = ?", rutina);
        assertThat(filas()).isEmpty();
    }

    private void renglon(UUID gimnasio, UUID rutina, Long ejercicio, Integer dia) {
        jdbc.update("INSERT INTO detalle_rutinas (gimnasio_id, rutina_id, ejercicio_id, series, repeticiones, dia_semana) "
                + "VALUES (?, ?, ?, 3, 10, ?)", gimnasio, rutina, ejercicio, dia);
    }

    /** Cada renglón completo menos la llave nueva. */
    private List<String> filas() {
        return jdbc.queryForList("SELECT (to_jsonb(d) - 'id')::text FROM detalle_rutinas d ORDER BY ejercicio_id, dia_semana", String.class);
    }

    private UUID cuenta(UUID gimnasio, String rol) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo) "
                + "SELECT ?, ?, ?, 'hash', r.id, TRUE FROM roles r WHERE r.nombre = ?", id, gimnasio, id + "@integracion.test", rol);
        return id;
    }

    private FluentConfiguration flyway() {
        return Flyway.configure().dataSource(url(""), usuario(), clave()).schemas(esquema).defaultSchema(esquema);
    }

    private static JdbcTemplate conexion(String busqueda) {
        return new JdbcTemplate(new DriverManagerDataSource(url(busqueda), usuario(), clave()));
    }

    private static String url(String busqueda) {
        String url = System.getenv("SAASGYM_IT_DB_URL");
        return busqueda.isEmpty() ? url : url + (url.contains("?") ? "&" : "?") + "currentSchema=" + busqueda;
    }

    private static String usuario() {
        return System.getenv().getOrDefault("SAASGYM_IT_DB_USER", "postgres");
    }

    private static String clave() {
        return System.getenv().getOrDefault("SAASGYM_IT_DB_PASSWORD", "postgres");
    }
}
