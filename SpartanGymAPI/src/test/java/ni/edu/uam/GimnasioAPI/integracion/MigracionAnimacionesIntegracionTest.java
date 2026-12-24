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

        flyway().target("30").load().migrate();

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

    /** V32 a V34 sobre una base con datos: no se pierde nada y solo cambia lo que dicen que cambia. */
    @Test
    void lasMigracionesDeEnviosRutinasYEjerciciosRespetanLosDatos() {
        flyway().target("31").load().migrate();
        UUID gimnasio = jdbc.queryForObject("SELECT id FROM gimnasios WHERE slug = 'spartan-gym'", UUID.class);
        UUID socio = cuenta(gimnasio, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Ana', 'Prueba')", socio, gimnasio);
        UUID entrenador = cuenta(gimnasio, "ROLE_ENTRENADOR");
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Luis', 'Prueba')", entrenador, gimnasio);
        UUID rutina = UUID.randomUUID();
        jdbc.update("INSERT INTO rutinas (id, gimnasio_id, socio_id, entrenador_id, nombre) VALUES (?, ?, ?, ?, 'Rutina mixta - Definicion')",
                rutina, gimnasio, socio, entrenador);
        jdbc.update("INSERT INTO detalle_rutinas (gimnasio_id, rutina_id, ejercicio_id) SELECT ?, ?, id FROM ejercicios WHERE nombre = 'Press banca'", gimnasio, rutina);
        jdbc.update("INSERT INTO ejercicios_completados (gimnasio_id, rutina_id, ejercicio_id, fecha) "
                + "SELECT ?, ?, id, CURRENT_DATE FROM ejercicios WHERE nombre = 'Press banca'", gimnasio, rutina);
        String fijo = "SELECT (to_jsonb(e) - 'gif_url' - 'nombre')::text FROM ejercicios e ORDER BY id";
        List<String> antes = jdbc.queryForList(fijo, String.class);

        flyway().load().migrate();

        // Ni códigos, ni alias, ni ningún otro dato del catálogo; nada se borra ni se une.
        assertThat(jdbc.queryForList(fijo, String.class)).isEqualTo(antes);
        assertThat(jdbc.queryForMap("SELECT nombre, quitada_en FROM rutinas WHERE id = ?", rutina))
                .containsEntry("nombre", "Rutina mixta - Definición").containsEntry("quitada_en", null);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM ejercicios_completados WHERE rutina_id = ?", Integer.class, rutina)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM envios_procesados", Integer.class)).isZero();

        assertThat(imagenDe("Press banca")).isEqualTo("/animaciones/0025.webp");
        assertThat(imagenDe("Remo con barra")).isEqualTo("/animaciones/0027.webp");
        assertThat(imagenDe("Sentadilla libre")).isEqualTo("/animaciones/0043.webp");
        assertThat(imagenDe("Press militar")).isEqualTo("/animaciones/1456.webp");
        assertThat(imagenDe("Peso muerto rumano")).isEqualTo("/animaciones/0085.webp");
        for (String sinDibujo : List.of("Curl bíceps", "Extensión de tríceps", "Hip thrust", "Plancha abdominal", "Caminadora inclinada")) {
            assertThat(imagenDe(sinDibujo)).as(sinDibujo).isNull();
        }
        assertThat(jdbc.queryForObject("SELECT gif_url FROM ejercicios WHERE codigo = '0179'", String.class)).isNull();
        assertThat(jdbc.queryForList("SELECT nombre FROM ejercicios WHERE codigo IN ('0221','0267','0595','0658','0691','0874') ORDER BY codigo", String.class))
                .containsExactly("Crunch abdominal con inclinación lateral en polea (sobre BOSU)",
                        "Crunch abdominal (manos sobre la cabeza)", "Crunch abdominal sentado en máquina (con almohadilla de pecho)",
                        "Flexión en pared (versión 2)", "Crunch abdominal lateral sentado (en pared)",
                        "Crunch abdominal de pie en polea (con cuerda)");
    }

    private UUID cuenta(UUID gimnasio, String rol) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo) "
                + "SELECT ?, ?, ?, 'hash', r.id, TRUE FROM roles r WHERE r.nombre = ?", id, gimnasio, id + "@integracion.test", rol);
        return id;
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
