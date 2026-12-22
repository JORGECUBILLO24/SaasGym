package ni.edu.uam.GimnasioAPI.integracion;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * De V25 a V28 con gimnasios que ya existían: V27 los dejó a todos en NIO y V28 les devuelve la
 * moneda que tenían guardada. Usa una base temporal propia, porque la de las demás pruebas ya está
 * en la última versión.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class MigracionMonedaIntegracionTest {

    private static final String URL = System.getenv("SAASGYM_IT_DB_URL");

    private final String base = "saasgym_mig_" + UUID.randomUUID().toString().replace("-", "");
    private JdbcTemplate servidor;
    private DriverManagerDataSource datos;
    private JdbcTemplate jdbc;

    @BeforeEach
    void crearBaseEnV25() {
        servidor = new JdbcTemplate(conexion(URL));
        servidor.execute("CREATE DATABASE " + base);
        datos = conexion(URL.replaceFirst("/[^/?]+(\\?.*)?$", "/" + base));
        jdbc = new JdbcTemplate(datos);
        migrarHasta("25");
    }

    @AfterEach
    void borrarBase() {
        servidor.execute("DROP DATABASE IF EXISTS " + base);
    }

    @Test
    void cadaGimnasioRecuperaLaMonedaQueTeniaGuardada() {
        UUID enDolares = gimnasio("{\"gymName\":\"A\",\"currency\":\"USD\"}");
        UUID enCordobas = gimnasio("{\"gymName\":\"B\",\"currency\":\"NIO\"}");
        UUID sinMoneda = gimnasio("{\"gymName\":\"C\"}");
        UUID sinConfiguracion = gimnasio(null);

        migrarHasta("28");

        assertThat(moneda(enDolares)).isEqualTo("USD");
        assertThat(moneda(enCordobas)).isEqualTo("NIO");
        assertThat(moneda(sinMoneda)).isEqualTo("NIO");
        assertThat(moneda(sinConfiguracion)).isEqualTo("NIO");
    }

    /** Un dato raro en un gimnasio no puede dejar la API sin arrancar ni a los demás sin su moneda. */
    @Test
    void unaConfiguracionRaraNoFrenaALasDemas() {
        UUID otraMoneda = gimnasio("{\"currency\":\"EUR\"}");
        UUID monedaNula = gimnasio("{\"currency\":null}");
        UUID jsonRoto = gimnasio("{esto no es json");
        UUID noEsObjeto = gimnasio("[]");
        // JSON válido que jsonb no admite: la configuración se guarda como texto y lo deja pasar.
        UUID caracterNulo = gimnasio("{\"currency\":\"USD\",\"address\":\"a\\u0000b\"}");
        UUID monedaIlegible = gimnasio("{\"currency\":\"\\u0000\"}");
        UUID numeroEnorme = gimnasio("{\"currency\":\"USD\",\"taxRate\":1e999999}");
        UUID enDolares = gimnasio("{\"currency\":\"USD\"}");

        migrarHasta("28");

        assertThat(moneda(otraMoneda)).isEqualTo("NIO");
        assertThat(moneda(monedaNula)).isEqualTo("NIO");
        assertThat(moneda(jsonRoto)).isEqualTo("NIO");
        assertThat(moneda(noEsObjeto)).isEqualTo("NIO");
        assertThat(moneda(caracterNulo)).isEqualTo("USD");
        assertThat(moneda(monedaIlegible)).isEqualTo("NIO");
        assertThat(moneda(numeroEnorme)).isEqualTo("USD");
        assertThat(moneda(enDolares)).isEqualTo("USD");
    }

    private UUID gimnasio(String configuracion) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO gimnasios (id, nombre_comercial, correo, slug) VALUES (?, ?, 'c@integracion.test', ?)",
                id, "Gym " + id, "gym-" + id);
        if (configuracion != null) {
            jdbc.update("INSERT INTO configuracion_app (gimnasio_id, id, configuracion_json) VALUES (?, 1, ?)", id, configuracion);
        }
        return id;
    }

    private String moneda(UUID gimnasio) {
        return jdbc.queryForObject("SELECT moneda FROM gimnasios WHERE id = ?", String.class, gimnasio);
    }

    private void migrarHasta(String version) {
        Flyway.configure().dataSource(datos).target(version).load().migrate();
        assertThat(jdbc.queryForObject("SELECT MAX(version::int) FROM flyway_schema_history", String.class)).isEqualTo(version);
    }

    private static DriverManagerDataSource conexion(String url) {
        return new DriverManagerDataSource(url,
                System.getenv().getOrDefault("SAASGYM_IT_DB_USER", "postgres"),
                System.getenv().getOrDefault("SAASGYM_IT_DB_PASSWORD", "postgres"));
    }
}
