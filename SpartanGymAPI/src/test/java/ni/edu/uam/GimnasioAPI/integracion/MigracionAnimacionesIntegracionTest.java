package ni.edu.uam.GimnasioAPI.integracion;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** La V30 cambia los GIF por animaciones sin perder ejercicios ni tocar lo que subió un gimnasio. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class MigracionAnimacionesIntegracionTest {

    private final String esquema = "v30_" + UUID.randomUUID().toString().replace("-", "");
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
    void cambiaLosGifPorAnimacionesYNoTocaNadaMas() {
        flyway().target("29").load().migrate();
        propio("Con GIF de la biblioteca", "/gifs/0025.gif");
        propio("Con GIF dudoso", "/gifs/0697.gif");
        propio("Con GIF que ya no existe", "/gifs/9999.gif");
        propio("Con foto propia", "/api/archivos/foto-del-gimnasio.webp");
        propio("Sin imagen", null);
        List<String> antes = resto();

        flyway().load().migrate();

        assertThat(resto()).isEqualTo(antes);
        assertThat(contar("gif_url LIKE '%gifs%'")).isZero();
        assertThat(contar("codigo IS NOT NULL AND gif_url IS NOT NULL")).isEqualTo(496);
        assertThat(contar("codigo IS NOT NULL AND gif_url IS NULL")).isEqualTo(40);
        assertThat(contar("codigo IS NOT NULL AND gif_url <> '/animaciones/' || codigo || '.webp'")).isZero();
        jdbc.queryForList("SELECT gif_url FROM ejercicios WHERE gif_url LIKE '/animaciones/%'", String.class)
                .forEach(ruta -> assertThat(new ClassPathResource("static" + ruta).exists()).as(ruta).isTrue());

        assertThat(imagenDe("Con GIF de la biblioteca")).isEqualTo("/animaciones/0025.webp");
        assertThat(imagenDe("Con GIF dudoso")).isNull();
        assertThat(imagenDe("Con GIF que ya no existe")).isNull();
        assertThat(imagenDe("Con foto propia")).isEqualTo("/api/archivos/foto-del-gimnasio.webp");
        assertThat(imagenDe("Sin imagen")).isNull();
    }

    private void propio(String nombre, String imagen) {
        jdbc.update("INSERT INTO ejercicios (nombre, grupo_muscular_id, gif_url) VALUES (?, (SELECT MIN(id) FROM grupos_musculares), ?)",
                nombre, imagen);
    }

    /** Cada ejercicio completo menos la imagen. */
    private List<String> resto() {
        return jdbc.queryForList("SELECT (to_jsonb(e) - 'gif_url')::text FROM ejercicios e ORDER BY id", String.class);
    }

    private int contar(String condicion) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM ejercicios WHERE " + condicion, Integer.class);
    }

    private String imagenDe(String nombre) {
        return jdbc.queryForObject("SELECT gif_url FROM ejercicios WHERE nombre = ?", String.class, nombre);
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
