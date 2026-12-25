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

    @Test
    void lasRenovacionesYVentasDeAntesQuedanEnlazadasYEnSuSucursal() {
        flyway().target("37").load().migrate();
        UUID gimnasio = gimnasio(true);
        UUID sucursal = jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, 'Centro', 'Managua', 10, '06:00', '20:00') RETURNING id", UUID.class, gimnasio);
        UUID socio = jdbc.queryForObject("INSERT INTO usuarios (gimnasio_id, email, password_hash, rol_id) "
                + "SELECT ?, 'vieja@integracion.test', 'x', id FROM roles WHERE nombre = 'ROLE_SOCIO' RETURNING id", UUID.class, gimnasio);
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Ana', 'López', ?)",
                socio, gimnasio, sucursal);
        Integer tipo = jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, 'Mensual', 30, 900) RETURNING id", Integer.class, gimnasio);
        UUID vencida = membresiaVieja(gimnasio, socio, tipo, "2026-01-01", "Vencida");
        UUID renovada = membresiaVieja(gimnasio, socio, tipo, "2026-03-01", "Renovada");
        UUID activa = membresiaVieja(gimnasio, socio, tipo, "2026-04-01", "Activa");
        UUID venta = jdbc.queryForObject("INSERT INTO ventas_productos (gimnasio_id, numero_factura, sucursal_id, cliente_nombre, metodo_pago, subtotal, impuesto, total) "
                + "VALUES (?, 'FP-1', ?, 'Ana', 'Efectivo', 20, 0, 20) RETURNING id", UUID.class, gimnasio, sucursal);
        for (String concepto : new String[]{"Venta de productos FP-1", "Agua"}) {
            jdbc.update("INSERT INTO movimientos_financieros (gimnasio_id, concepto, monto, tipo, metodo, categoria, usuario) "
                    + "VALUES (?, ?, 20, 'ingreso', 'Efectivo', 'Venta de productos', 'x')", gimnasio, concepto);
        }

        flyway().load().migrate();

        assertThat(anterior(activa)).isEqualTo(renovada);
        // La que ya había vencido no la cerró la renovación: anular no puede revivirla.
        assertThat(anterior(renovada)).isNull();
        assertThat(anterior(vencida)).isNull();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM pagos WHERE sucursal_id = ?", Integer.class, sucursal)).isEqualTo(3);
        assertThat(jdbc.queryForList("SELECT venta_id FROM movimientos_financieros WHERE venta_id IS NOT NULL", UUID.class)).containsExactly(venta);
    }

    private UUID membresiaVieja(UUID gimnasio, UUID socio, Integer tipo, String cobrada, String estado) {
        UUID pago = jdbc.queryForObject("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago, estado, fecha_transaccion) "
                + "VALUES (?, ?, 900, 'Efectivo', 'Confirmado', ?::timestamp) RETURNING id", UUID.class, gimnasio, socio, cobrada);
        return jdbc.queryForObject("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, ?::date, ?::date + 30, ?) RETURNING id", UUID.class, gimnasio, socio, tipo, pago, cobrada, cobrada, estado);
    }

    private UUID anterior(UUID membresia) {
        return jdbc.queryForObject("SELECT anterior_id FROM membresias_socio WHERE id = ?", UUID.class, membresia);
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
