package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.configuration.FluentConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Al desplegar la V29, los gimnasios que ya existen quedan sin cobro: ninguno puede suspenderse. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class MigracionSuscripcionesIntegracionTest {

    private final String esquema = "v29_" + UUID.randomUUID().toString().replace("-", "");
    private JdbcTemplate raiz;
    private JdbcTemplate jdbc;

    @BeforeEach
    void preparar() {
        raiz = conexion("");
        // Un esquema aparte y vacío, para partir de la base como está hoy sin tocar la de las demás pruebas.
        raiz.execute("CREATE EXTENSION IF NOT EXISTS \"uuid-ossp\" SCHEMA public");
        raiz.execute("CREATE SCHEMA " + esquema);
        jdbc = conexion(esquema + ",public");
    }

    @AfterEach
    void limpiar() {
        raiz.execute("DROP SCHEMA IF EXISTS " + esquema + " CASCADE");
    }

    @Test
    void ningunGimnasioExistenteQuedaConCobro() {
        flyway().target("27").load().migrate();
        UUID suspendido = gimnasio(false);
        UUID activo = gimnasio(true);

        flyway().load().migrate();

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM gimnasios", Integer.class)).isEqualTo(4);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM suscripciones", Integer.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM plataforma_eventos", Integer.class)).isZero();
        // Lo que había no cambia: el suspendido a mano sigue suspendido y el activo sigue activo.
        assertThat(jdbc.queryForObject("SELECT activo FROM gimnasios WHERE id = ?", Boolean.class, suspendido)).isFalse();
        assertThat(jdbc.queryForObject("SELECT activo FROM gimnasios WHERE id = ?", Boolean.class, activo)).isTrue();
        assertThat(ReglaSuscripcion.suspendido(null, LocalDate.of(2099, 12, 31))).isFalse();
    }

    @Test
    void laBaseNoAceptaLoQueNoTieneSentido() {
        flyway().load().migrate();
        UUID gimnasio = gimnasio(true);
        UUID otro = gimnasio(true);

        // La plataforma no se cobra a sí misma.
        rechaza("INSERT INTO suscripciones (gimnasio_id) VALUES ('00000000-0000-4000-8000-000000000001')");
        rechaza("INSERT INTO suscripciones (gimnasio_id, modalidad) VALUES ('" + gimnasio + "', 'COBRO')");
        rechaza("INSERT INTO suscripciones (gimnasio_id, vence_el) VALUES ('" + gimnasio + "', '2027-01-01')");
        rechaza("INSERT INTO suscripciones (gimnasio_id, precio_base) VALUES ('" + gimnasio + "', -1)");
        rechaza("INSERT INTO suscripciones (gimnasio_id, moneda_cobro) VALUES ('" + gimnasio + "', 'EUR')");

        jdbc.update("INSERT INTO suscripciones (gimnasio_id) VALUES (?), (?)", gimnasio, otro);
        UUID pago = jdbc.queryForObject("""
                INSERT INTO suscripcion_pagos (gimnasio_id, clave, fecha, monto, moneda, metodo, meses, registrado_por_correo, registrado_en)
                VALUES (?, uuid_generate_v4(), '2027-01-01', 1, 'USD', 'Otro', 1, 'plataforma@integracion.test', NOW()) RETURNING id
                """, UUID.class, gimnasio);
        // El pago de un gimnasio no puede mover la fecha de otro.
        rechaza("INSERT INTO suscripcion_movimientos (gimnasio_id, tipo, pago_id) VALUES ('" + otro + "', 'PAGO', '" + pago + "')");
        rechaza("INSERT INTO suscripcion_movimientos (gimnasio_id, tipo) VALUES ('" + gimnasio + "', 'VIGENCIA')");
        rechaza("INSERT INTO suscripcion_movimientos (gimnasio_id, tipo, clave) VALUES ('" + gimnasio + "', 'DIAS', uuid_generate_v4())");
        rechaza("UPDATE suscripcion_pagos SET anulado_en = NOW()");
        jdbc.update("INSERT INTO suscripcion_movimientos (gimnasio_id, tipo, pago_id) VALUES (?, 'PAGO', ?)", gimnasio, pago);
    }

    @Test
    void losClientesQueYaEstabanRecibenSuNumeroPorOrdenDeAltaYNingunPlanSePublicaSolo() {
        flyway().target("37").load().migrate();
        UUID segundo = gimnasio(true);
        UUID primero = gimnasio(true);
        jdbc.update("UPDATE gimnasios SET fecha_alta = '2020-01-02' WHERE id = ?", segundo);
        jdbc.update("UPDATE gimnasios SET fecha_alta = '2020-01-01' WHERE id = ?", primero);
        jdbc.update("INSERT INTO planes_plataforma (nombre, precio, moneda) VALUES ('Uno', 1, 'USD')");

        flyway().load().migrate();

        assertThat(numero(primero)).isEqualTo(1001);
        assertThat(numero(segundo)).isEqualTo(1002);
        assertThat(jdbc.queryForObject("SELECT numero FROM gimnasios WHERE es_plataforma", Integer.class)).isNull();
        // 1003 es el gimnasio con que nace la base.
        assertThat(numero(gimnasio(true))).isEqualTo(1004);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM planes_plataforma WHERE publico", Integer.class)).isZero();
    }

    private Integer numero(UUID gimnasio) {
        return jdbc.queryForObject("SELECT numero FROM gimnasios WHERE id = ?", Integer.class, gimnasio);
    }

    private void rechaza(String sql) {
        assertThatThrownBy(() -> jdbc.execute(sql)).as(sql).isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID gimnasio(boolean activo) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO gimnasios (id, nombre_comercial, correo, slug, activo) VALUES (?, ?, 'c@integracion.test', ?, ?)",
                id, "Gym " + id, "gym-" + id, activo);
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
