package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.demo.CargarDatosDemo;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** El comando que carga el "Gimnasio Demo": no toca a nadie más, no duplica y no deja nada a medias. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class DatosDemoIntegracionTest {

    /** Al azar en cada corrida: en el repositorio no hay ninguna contraseña de las cuentas demo. */
    private static final String CLAVE = "demo-" + UUID.randomUUID();

    private final String esquema = "demo_" + UUID.randomUUID().toString().replace("-", "");
    private JdbcTemplate raiz;
    private JdbcTemplate jdbc;
    private UUID otro;
    private String salida;

    @BeforeEach
    void preparar() {
        raiz = conexion("");
        // Esquema aparte: las demás pruebas no ven el gimnasio demo ni este ve los de ellas.
        raiz.execute("CREATE EXTENSION IF NOT EXISTS \"uuid-ossp\" SCHEMA public");
        raiz.execute("CREATE SCHEMA " + esquema);
        Flyway.configure().dataSource(url(""), usuario(), clave()).schemas(esquema).defaultSchema(esquema).load().migrate();
        jdbc = conexion(esquema + ",public");
        otroGimnasioConDatos();
    }

    @AfterEach
    void limpiar() {
        raiz.execute("DROP SCHEMA IF EXISTS " + esquema + " CASCADE");
    }

    @Test
    void cargaElGimnasioDemoSinCambiarNiUnaFilaDeLosDemas() {
        Map<String, List<String>> antes = foto(null);

        assertThat(cargar(CLAVE)).as(salida).isZero();

        UUID demo = demo();
        assertThat(foto(demo)).isEqualTo(antes);

        assertThat(contar("sucursales", demo)).isEqualTo(2);
        assertThat(contar("socios", demo)).isEqualTo(30);
        assertThat(contar("personal", demo)).isEqualTo(6);
        assertThat(contar("productos_inventario", demo)).isEqualTo(12);
        assertThat(contar("ventas_productos", demo)).isGreaterThan(30);
        assertThat(contar("asistencias", demo)).isGreaterThan(300);
        assertThat(contar("rutinas", demo)).isEqualTo(12);
        assertThat(contar("mensajes_conversacion", demo)).isGreaterThan(10);

        // Activas (algunas a punto de vencer) y vencidas, y coherentes con el día de hoy.
        assertThat(socios(demo, "estado = 'Activa' AND fecha_vencimiento >= CURRENT_DATE + 8")).isEqualTo(20);
        assertThat(socios(demo, "estado = 'Activa' AND fecha_vencimiento BETWEEN CURRENT_DATE AND CURRENT_DATE + 7")).isEqualTo(5);
        assertThat(socios(demo, "estado = 'Vencida' AND fecha_vencimiento < CURRENT_DATE")).isEqualTo(5);

        // Tres meses de historia y nada en el futuro.
        for (String columna : List.of("pagos.fecha_transaccion", "asistencias.fecha_hora",
                "ventas_productos.fecha_creacion", "movimientos_financieros.fecha_transaccion")) {
            String[] partes = columna.split("\\.");
            assertThat(jdbc.queryForObject("SELECT MIN(" + partes[1] + ") < NOW() - INTERVAL '60 days' "
                    + "AND MIN(" + partes[1] + ") > NOW() - INTERVAL '100 days' "
                    + "AND MAX(" + partes[1] + ") <= NOW() AT TIME ZONE 'UTC' FROM " + partes[0]
                    + " WHERE gimnasio_id = ?", Boolean.class, demo)).as(columna).isTrue();
        }
        // Las cuotas se cobran en pagos: si además fueran movimientos se contarían dos veces.
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM movimientos_financieros WHERE gimnasio_id = ? "
                + "AND categoria ILIKE 'membres%'", Integer.class, demo)).isZero();

        // Sin fila de suscripción es "sin cobro": no puede suspenderse.
        assertThat(contar("suscripciones", demo)).isZero();

        assertThat(jdbc.queryForList("SELECT email FROM usuarios WHERE gimnasio_id = ?", String.class, demo))
                .hasSize(36).allMatch(correo -> correo.endsWith(".test"));
        BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder();
        assertThat(jdbc.queryForList("SELECT DISTINCT password_hash FROM usuarios WHERE gimnasio_id = ?", String.class, demo))
                .allMatch(hash -> bcrypt.matches(CLAVE, hash));
        assertThat(salida).contains("gimnasio-demo", "admin@demo.saasgym.test").doesNotContain(CLAVE);
    }

    @Test
    void laSegundaVezNoCambiaNada() {
        assertThat(cargar(CLAVE)).isZero();
        Map<String, List<String>> despues = foto(null);

        assertThat(cargar("demo-" + UUID.randomUUID())).isZero();

        assertThat(salida).contains("ya existe");
        assertThat(foto(null)).isEqualTo(despues);
    }

    @Test
    void sinUnaContrasenaValidaNoCreaNada() {
        Map<String, List<String>> antes = foto(null);

        for (String mala : new String[]{null, "", "corta", "password123"}) {
            assertThat(cargar(mala)).as(String.valueOf(mala)).isNotZero();
            assertThat(salida).contains("DEMO_PASSWORD");
        }

        assertThat(foto(null)).isEqualTo(antes);
    }

    @Test
    void sinSaberAQueBaseIrNoSeConectaANinguna() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int codigo = CargarDatosDemo.ejecutar(Map.of("DEMO_PASSWORD", CLAVE),
                new PrintStream(bytes, true, StandardCharsets.UTF_8));

        assertThat(codigo).isNotZero();
        assertThat(bytes.toString(StandardCharsets.UTF_8)).contains("SPRING_DATASOURCE_URL");
    }

    @Test
    void siFallaAMitadNoQuedaNadaAMedias() {
        // Los mensajes son de lo último que se inserta.
        jdbc.execute("CREATE FUNCTION falla_de_prueba() RETURNS trigger AS $$ BEGIN RAISE EXCEPTION 'falla de prueba'; "
                + "END $$ LANGUAGE plpgsql");
        jdbc.execute("CREATE TRIGGER falla BEFORE INSERT ON mensajes_conversacion FOR EACH ROW EXECUTE FUNCTION falla_de_prueba()");
        Map<String, List<String>> antes = foto(null);

        assertThat(cargar(CLAVE)).isNotZero();

        assertThat(salida).contains("No se cargó nada").doesNotContain(CLAVE);
        assertThat(foto(null)).isEqualTo(antes);
    }

    private int cargar(String password) {
        Map<String, String> entorno = new LinkedHashMap<>();
        entorno.put("SPRING_DATASOURCE_URL", url(esquema + ",public"));
        entorno.put("SPRING_DATASOURCE_USERNAME", usuario());
        entorno.put("SPRING_DATASOURCE_PASSWORD", clave());
        if (password != null) {
            entorno.put("DEMO_PASSWORD", password);
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        int codigo = CargarDatosDemo.ejecutar(entorno, new PrintStream(bytes, true, StandardCharsets.UTF_8));
        salida = bytes.toString(StandardCharsets.UTF_8);
        return codigo;
    }

    /**
     * Todas las filas de todas las tablas, como texto. Con un gimnasio, deja fuera las suyas: en las
     * tablas sin gimnasio_id (catálogos) no puede haber ni una diferencia.
     */
    private Map<String, List<String>> foto(UUID sin) {
        Map<String, List<String>> tablas = new LinkedHashMap<>();
        for (String tabla : jdbc.queryForList("SELECT table_name FROM information_schema.tables "
                + "WHERE table_schema = ? AND table_type = 'BASE TABLE' ORDER BY table_name", String.class, esquema)) {
            String columna = tabla.equals("gimnasios") ? "id" : "gimnasio_id";
            boolean tiene = jdbc.queryForObject("SELECT COUNT(*) FROM information_schema.columns "
                    + "WHERE table_schema = ? AND table_name = ? AND column_name = ?", Integer.class, esquema, tabla, columna) > 0;
            String filtro = sin != null && tiene ? " WHERE t." + columna + " IS DISTINCT FROM '" + sin + "'" : "";
            tablas.put(tabla, jdbc.queryForList("SELECT row_to_json(t)::text FROM " + tabla + " t" + filtro
                    + " ORDER BY 1", String.class));
        }
        assertThat(tablas).containsKeys("usuarios", "membresias_socio", "ejercicios", "roles");
        return tablas;
    }

    private UUID demo() {
        return jdbc.queryForObject("SELECT id FROM gimnasios WHERE slug = 'gimnasio-demo'", UUID.class);
    }

    private int contar(String tabla, UUID gimnasio) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + tabla + " WHERE gimnasio_id = ?", Integer.class, gimnasio);
    }

    private int socios(UUID gimnasio, String condicion) {
        return jdbc.queryForObject("SELECT COUNT(DISTINCT socio_id) FROM membresias_socio WHERE gimnasio_id = ? AND "
                + condicion, Integer.class, gimnasio);
    }

    /** Con una membresía ya vencida que sigue "Activa": si algo corriera las tareas diarias, cambiaría. */
    private void otroGimnasioConDatos() {
        otro = UUID.randomUUID();
        jdbc.update("INSERT INTO gimnasios (id, nombre_comercial, correo, slug) VALUES (?, 'Otro Gimnasio', 'c@integracion.test', 'otro')", otro);
        UUID sucursal = jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, 'Central', 'Managua', 50, '06:00', '22:00') RETURNING id", UUID.class, otro);
        UUID socio = jdbc.queryForObject("INSERT INTO usuarios (gimnasio_id, email, password_hash, rol_id) VALUES "
                + "(?, 'socio@otro.integracion.test', 'hash', (SELECT id FROM roles WHERE nombre = 'ROLE_SOCIO')) RETURNING id", UUID.class, otro);
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id, estado_acceso) "
                + "VALUES (?, ?, 'Ana', 'Prueba', ?, 'Activo')", socio, otro, sucursal);
        int plan = jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, 'Mensual', 30, 700) RETURNING id", Integer.class, otro);
        UUID pago = jdbc.queryForObject("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago) "
                + "VALUES (?, ?, 700, 'Efectivo') RETURNING id", UUID.class, otro, socio);
        jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, CURRENT_DATE - 31, CURRENT_DATE - 1, 'Activa')", otro, socio, plan, pago);
        jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id) VALUES (?, ?)", otro, socio);
        jdbc.update("INSERT INTO productos_inventario (gimnasio_id, nombre, categoria, precio, stock, sucursal_id) "
                + "VALUES (?, 'Agua 600 ml', 'Bebidas', 20, 5, ?)", otro, sucursal);
        jdbc.update("INSERT INTO movimientos_financieros (gimnasio_id, concepto, monto, tipo, metodo, categoria, usuario) "
                + "VALUES (?, 'Alquiler', 100, 'gasto', 'Efectivo', 'Alquiler', 'Prueba')", otro);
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
