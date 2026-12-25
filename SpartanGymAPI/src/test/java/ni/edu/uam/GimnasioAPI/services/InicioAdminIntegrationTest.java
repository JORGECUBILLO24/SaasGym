package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.InicioAdminResponse;
import ni.edu.uam.GimnasioAPI.integracion.IntegracionPostgresBase;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Inicio del administrador contra un PostgreSQL real: ingresos del mes en el calendario del
 * gimnasio aunque el servidor guarde en UTC, comparación con el mismo tramo del mes anterior,
 * tasa de renovación de 30 días y pendientes, con filtro de sucursal y aislamiento por gimnasio.
 *
 * El reloj del gimnasio se fija en 2031 para que los datos de otras pruebas (fechados hoy) no
 * caigan en los meses que se miran; el servidor se pone en UTC como en Render.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class InicioAdminIntegrationTest extends IntegracionPostgresBase {

    private static final ZoneId MANAGUA = ZoneId.of("America/Managua");

    @Autowired private ReporteService reporteService;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private NotificacionService notificacionService;

    private final List<UUID> usuarios = new ArrayList<>();
    private TimeZone zonaOriginal;
    private UUID gimnasioB;
    private UUID sucursal;
    private UUID otraSucursal;
    private UUID sucursalB;
    private int tipo;
    private int tipoB;
    private UUID cuenta;
    private UUID cuentaB;
    private UUID socio;
    private String sufijo;

    @BeforeEach
    void preparar() {
        zonaOriginal = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));

        sufijo = UUID.randomUUID().toString().substring(0, 8);
        gimnasioB = UUID.randomUUID();
        jdbc.update("INSERT INTO gimnasios (id, nombre_comercial, correo, slug) VALUES (?, ?, ?, ?)",
                gimnasioB, "Gym B inicio " + sufijo, "bi-" + sufijo + "@integracion.test", "gym-bi-" + sufijo);
        sucursal = crearSucursal(gimnasioPruebasId, "Sucursal IT inicio");
        otraSucursal = crearSucursal(gimnasioPruebasId, "Otra sucursal IT inicio");
        sucursalB = crearSucursal(gimnasioB, "Sucursal B IT inicio");
        tipo = crearTipo(gimnasioPruebasId, "Plan IT inicio " + sufijo);
        tipoB = crearTipo(gimnasioB, "Plan IT inicio B " + sufijo);
        cuenta = crearCuenta(gimnasioPruebasId);
        cuentaB = crearCuenta(gimnasioB);
        socio = crearSocio(gimnasioPruebasId, sucursal, "pagos");
    }

    @AfterEach
    void limpiar() {
        TimeZone.setDefault(zonaOriginal);
        FechaNegocio.restablecer();
        for (UUID usuario : usuarios) {
            jdbc.update("DELETE FROM solicitudes_pago_membresia WHERE socio_id = ?", usuario);
            jdbc.update("DELETE FROM membresias_socio WHERE socio_id = ?", usuario);
            jdbc.update("DELETE FROM pagos WHERE socio_id = ?", usuario);
        }
        jdbc.update("DELETE FROM ventas_productos WHERE sucursal_id IN (?, ?, ?)", sucursal, otraSucursal, sucursalB);
        jdbc.update("DELETE FROM movimientos_financieros WHERE sucursal_id IN (?, ?, ?)", sucursal, otraSucursal, sucursalB);
        for (UUID usuario : usuarios) {
            jdbc.update("DELETE FROM socios WHERE usuario_id = ?", usuario);
            jdbc.update("DELETE FROM usuarios WHERE id = ?", usuario);
        }
        jdbc.update("DELETE FROM cuentas_bancarias WHERE id IN (?, ?)", cuenta, cuentaB);
        jdbc.update("DELETE FROM sucursales WHERE id IN (?, ?, ?)", sucursal, otraSucursal, sucursalB);
        jdbc.update("DELETE FROM tipos_membresia WHERE id IN (?, ?)", tipo, tipoB);
        jdbc.update("DELETE FROM gimnasios WHERE id = ?", gimnasioB);
    }

    // ---------- Ingresos del mes ----------

    @Test
    void unPagoDel30DeNoviembreALas19DeManaguaCuentaEnNoviembreYNoEnDiciembre() {
        // Render guarda en UTC: 30-nov 19:00 de Managua queda como 1-dic 01:00.
        pago(socio, "100.00", "2031-12-01 01:00:00");
        // 1-dic 01:00 de Managua queda como 1-dic 07:00: ese sí es de diciembre.
        pago(socio, "40.00", "2031-12-01 07:00:00");

        hoyEs(2031, 11, 30);
        assertThat(inicio(sucursal).getIngresosMes()).isEqualByComparingTo("100.00");

        hoyEs(2031, 12, 1);
        assertThat(inicio(sucursal).getIngresosMes()).isEqualByComparingTo("40.00");
    }

    @Test
    void lasCifrasDelMesPasadoNoEntranEnIngresosDelMes_niSuMargen() {
        pago(socio, "500.00", "2031-11-15 15:00:00");
        movimiento(gimnasioPruebasId, sucursal, "gasto", "300.00", "2031-11-20 15:00:00");
        pago(socio, "80.00", "2031-12-03 15:00:00");
        movimiento(gimnasioPruebasId, sucursal, "ingreso", "20.00", "2031-12-05 15:00:00");
        movimiento(gimnasioPruebasId, sucursal, "gasto", "25.00", "2031-12-06 15:00:00");
        // Un pago pendiente no es ingreso todavía.
        jdbc.update("INSERT INTO pagos (sucursal_id, gimnasio_id, socio_id, monto, metodo_pago, estado, fecha_transaccion) "
                + "SELECT sucursal_id, ?, usuario_id, 999.00, 'Transferencia', 'Pendiente', '2031-12-04 15:00:00' FROM socios WHERE usuario_id = ?", gimnasioPruebasId, socio);
        hoyEs(2031, 12, 21);

        InicioAdminResponse inicio = inicio(sucursal);

        assertThat(inicio.getIngresosMes()).isEqualByComparingTo("100.00"); // 80 de pago + 20 de movimiento
        assertThat(inicio.getGastosMes()).isEqualByComparingTo("25.00");
        assertThat(inicio.getMargenMes()).isEqualTo(75.0);
        // El resumen de Reportes sigue sumando toda la historia.
        assertThat(reporteService.obtenerResumen(sucursal.toString()).getIngresosTotales()).isEqualByComparingTo("600.00");
    }

    // ---------- Rendimiento: mismo tramo del mes anterior ----------

    @Test
    void el21DeDiciembreSeComparaContraEl1Al21DeNoviembre() {
        pago(socio, "180.00", "2031-12-03 15:00:00");
        pago(socio, "100.00", "2031-11-10 15:00:00");
        pago(socio, "50.00", "2031-11-22 02:00:00");  // 21-nov 20:00 de Managua: dentro del tramo
        pago(socio, "500.00", "2031-11-22 18:00:00"); // 22-nov 12:00 de Managua: fuera del tramo
        hoyEs(2031, 12, 21);

        InicioAdminResponse inicio = inicio(sucursal);

        assertThat(inicio.getInicioTramoAnterior()).isEqualTo(LocalDate.of(2031, 11, 1));
        assertThat(inicio.getFinTramoAnterior()).isEqualTo(LocalDate.of(2031, 11, 21));
        assertThat(inicio.getIngresosTramoAnterior()).isEqualByComparingTo("150.00");
        assertThat(inicio.getVariacionIngresos()).isEqualTo(20.0);
    }

    @Test
    void el31DeMarzoSeComparaContraTodoFebrero() {
        pago(socio, "80.00", "2031-03-01 04:00:00"); // 28-feb 22:00 de Managua: último día de febrero
        pago(socio, "60.00", "2031-03-01 07:00:00"); // 1-mar 01:00 de Managua
        pago(socio, "40.00", "2031-03-31 20:00:00");
        hoyEs(2031, 3, 31);

        InicioAdminResponse inicio = inicio(sucursal);

        assertThat(inicio.getFinTramoAnterior()).isEqualTo(LocalDate.of(2031, 2, 28));
        assertThat(inicio.getIngresosTramoAnterior()).isEqualByComparingTo("80.00");
        assertThat(inicio.getIngresosMes()).isEqualByComparingTo("100.00");
        assertThat(inicio.getVariacionIngresos()).isEqualTo(25.0);
    }

    @Test
    void sinIngresosEnElMesAnteriorNoHayPorcentaje() {
        pago(socio, "70.00", "2031-12-10 15:00:00");
        hoyEs(2031, 12, 21);

        InicioAdminResponse inicio = inicio(sucursal);

        assertThat(inicio.getIngresosTramoAnterior()).isEqualByComparingTo("0");
        assertThat(inicio.getVariacionIngresos()).isNull();
    }

    // ---------- Rendimiento: tasa de renovación de 30 días ----------

    @Test
    void laTasaDeRenovacionCuentaVencidosYRenovados_conRenovacionAnticipada() {
        hoyEs(2031, 12, 21);
        InicioAdminResponse antes = inicio(null);
        LocalDate hoy = FechaNegocio.hoy();

        UUID vencioYRenovo = crearSocio(gimnasioPruebasId, sucursal, "renovo");
        membresia(gimnasioPruebasId, tipo, vencioYRenovo, hoy.minusDays(11), "Vencida");
        membresia(gimnasioPruebasId, tipo, vencioYRenovo, hoy.plusDays(24), "Activa");

        UUID vencioSinRenovar = crearSocio(gimnasioPruebasId, sucursal, "sinrenovar");
        membresia(gimnasioPruebasId, tipo, vencioSinRenovar, hoy.minusDays(16), "Vencida");

        // Renovó antes de vencer: la vieja queda Renovada con su fecha original, la nueva Activa.
        UUID renovoAntes = crearSocio(gimnasioPruebasId, sucursal, "anticipado");
        membresia(gimnasioPruebasId, tipo, renovoAntes, hoy.minusDays(9), "Renovada");
        membresia(gimnasioPruebasId, tipo, renovoAntes, hoy.plusDays(21), "Activa");

        // Ayer fue su último día y el proceso nocturno aún no la pasó a Vencida.
        UUID sinProcesar = crearSocio(gimnasioPruebasId, sucursal, "sinprocesar");
        membresia(gimnasioPruebasId, tipo, sinProcesar, hoy.minusDays(1), "Activa");

        // No cuentan: vence hoy (sigue vigente), venció hace más de 30 días, pago sin confirmar.
        UUID venceHoy = crearSocio(gimnasioPruebasId, sucursal, "vencehoy");
        membresia(gimnasioPruebasId, tipo, venceHoy, hoy, "Activa");
        UUID hace40 = crearSocio(gimnasioPruebasId, sucursal, "hace40");
        membresia(gimnasioPruebasId, tipo, hace40, hoy.minusDays(40), "Vencida");
        UUID pendiente = crearSocio(gimnasioPruebasId, sucursal, "pendiente");
        membresia(gimnasioPruebasId, tipo, pendiente, hoy.minusDays(5), "Pendiente");

        // Otra sucursal del mismo gimnasio: cuenta sin filtro, no con el de la sucursal.
        UUID otraSucursalSocio = crearSocio(gimnasioPruebasId, otraSucursal, "otrasucursal");
        membresia(gimnasioPruebasId, tipo, otraSucursalSocio, hoy.minusDays(3), "Vencida");

        // Otro gimnasio: no cuenta nunca.
        UUID otroGimnasio = crearSocio(gimnasioB, sucursalB, "gymb");
        membresia(gimnasioB, tipoB, otroGimnasio, hoy.minusDays(4), "Vencida");
        membresia(gimnasioB, tipoB, otroGimnasio, hoy.plusDays(26), "Activa");

        InicioAdminResponse deLaSucursal = inicio(sucursal);
        assertThat(deLaSucursal.getSociosConVencimiento()).isEqualTo(4);
        assertThat(deLaSucursal.getSociosRenovados()).isEqualTo(2);
        assertThat(deLaSucursal.getTasaRenovacion()).isEqualTo(50.0);

        InicioAdminResponse todas = inicio(null);
        assertThat(todas.getSociosConVencimiento() - antes.getSociosConVencimiento()).isEqualTo(5);
        assertThat(todas.getSociosRenovados() - antes.getSociosRenovados()).isEqualTo(2);
    }

    @Test
    void sinVencimientosEnElPeriodoLaTasaQuedaVacia() {
        hoyEs(2031, 12, 21);

        InicioAdminResponse inicio = inicio(sucursal);

        assertThat(inicio.getSociosConVencimiento()).isZero();
        assertThat(inicio.getTasaRenovacion()).isNull();
    }

    // ---------- Pendientes ----------

    @Test
    void cuentaTransferenciasPorValidarYPedidosPorRetirar_porSucursalYGimnasio() {
        InicioAdminResponse antes = inicio(null);

        UUID otro = crearSocio(gimnasioPruebasId, sucursal, "aprobada");
        UUID deOtraSucursal = crearSocio(gimnasioPruebasId, otraSucursal, "transfotra");
        UUID deOtroGimnasio = crearSocio(gimnasioB, sucursalB, "transfb");
        solicitud(gimnasioPruebasId, socio, tipo, cuenta, "Pendiente");
        solicitud(gimnasioPruebasId, otro, tipo, cuenta, "Aprobada");
        solicitud(gimnasioPruebasId, deOtraSucursal, tipo, cuenta, "Pendiente");
        solicitud(gimnasioB, deOtroGimnasio, tipoB, cuentaB, "Pendiente");

        LocalDateTime ahora = LocalDateTime.now();
        pedido(gimnasioPruebasId, sucursal, "Pendiente", ahora.plusHours(5));
        pedido(gimnasioPruebasId, sucursal, "Pendiente", ahora.plusHours(20));
        pedido(gimnasioPruebasId, sucursal, "Pendiente", ahora.minusHours(1)); // ya venció: lo cancela el proceso
        pedido(gimnasioPruebasId, sucursal, "Completada", ahora.plusHours(5));
        pedido(gimnasioPruebasId, otraSucursal, "Pendiente", ahora.plusHours(5));
        pedido(gimnasioB, sucursalB, "Pendiente", ahora.plusHours(5));

        InicioAdminResponse deLaSucursal = inicio(sucursal);
        assertThat(deLaSucursal.getTransferenciasPorValidar()).isEqualTo(1);
        assertThat(deLaSucursal.getPedidosPorRetirar()).isEqualTo(2);

        InicioAdminResponse todas = inicio(null);
        assertThat(todas.getTransferenciasPorValidar() - antes.getTransferenciasPorValidar()).isEqualTo(2);
        assertThat(todas.getPedidosPorRetirar() - antes.getPedidosPorRetirar()).isEqualTo(3);
    }

    @Test
    void losIngresosSinSucursalNoMezclanOtroGimnasio() {
        hoyEs(2031, 12, 21);
        BigDecimal antes = inicio(null).getIngresosMes();
        UUID socioB = crearSocio(gimnasioB, sucursalB, "ingresosb");
        jdbc.update("INSERT INTO pagos (sucursal_id, gimnasio_id, socio_id, monto, metodo_pago, estado, fecha_transaccion) "
                + "SELECT sucursal_id, ?, usuario_id, 5000.00, 'Efectivo', 'Confirmado', '2031-12-10 15:00:00' FROM socios WHERE usuario_id = ?", gimnasioB, socioB);
        movimiento(gimnasioB, sucursalB, "ingreso", "700.00", "2031-12-10 15:00:00");
        pago(socio, "30.00", "2031-12-10 15:00:00");

        assertThat(inicio(null).getIngresosMes().subtract(antes)).isEqualByComparingTo("30.00");
    }

    // ---------- Utilidades ----------

    private InicioAdminResponse inicio(UUID sucursalId) {
        return reporteService.obtenerInicio(sucursalId == null ? null : sucursalId.toString());
    }

    private void hoyEs(int anio, int mes, int dia) {
        // Mediodía en Managua: el día del gimnasio es el indicado.
        FechaNegocio.usarReloj(Clock.fixed(LocalDateTime.of(anio, mes, dia, 12, 0).atZone(MANAGUA).toInstant(), MANAGUA));
    }

    private void pago(UUID socioId, String monto, String fechaUtc) {
        jdbc.update("INSERT INTO pagos (sucursal_id, gimnasio_id, socio_id, monto, metodo_pago, estado, fecha_transaccion) "
                + "SELECT sucursal_id, ?, usuario_id, ?, 'Efectivo', 'Confirmado', ?::timestamp FROM socios WHERE usuario_id = ?", gimnasioPruebasId, new BigDecimal(monto), fechaUtc, socioId);
    }

    private void movimiento(UUID gimnasio, UUID sucursalId, String tipoMovimiento, String monto, String fechaUtc) {
        jdbc.update("INSERT INTO movimientos_financieros (gimnasio_id, concepto, monto, tipo, metodo, categoria, usuario, sucursal_id, fecha_transaccion) "
                        + "VALUES (?, 'IT inicio', ?, ?, 'Efectivo', 'Varios', 'it', ?, ?::timestamp)",
                gimnasio, new BigDecimal(monto), tipoMovimiento, sucursalId, fechaUtc);
    }

    private void membresia(UUID gimnasio, int tipoId, UUID socioId, LocalDate vence, String estado) {
        UUID pagoId = jdbc.queryForObject("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago, estado) "
                + "VALUES (?, ?, 25.00, 'Efectivo', 'Confirmado') RETURNING id", UUID.class, gimnasio, socioId);
        jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)", gimnasio, socioId, tipoId, pagoId, vence.minusDays(30), vence, estado);
    }

    private void solicitud(UUID gimnasio, UUID socioId, int tipoId, UUID cuentaId, String estado) {
        jdbc.update("INSERT INTO solicitudes_pago_membresia (gimnasio_id, socio_id, tipo_membresia_id, cuenta_bancaria_id, monto, referencia, estado) "
                        + "VALUES (?, ?, ?, ?, 25.00, ?, ?)",
                gimnasio, socioId, tipoId, cuentaId, "REF" + UUID.randomUUID().toString().substring(0, 8), estado);
    }

    private void pedido(UUID gimnasio, UUID sucursalId, String estado, LocalDateTime expira) {
        String codigo = UUID.randomUUID().toString().replace("-", "").substring(0, 10).toUpperCase();
        jdbc.update("INSERT INTO ventas_productos (gimnasio_id, numero_factura, sucursal_id, cliente_nombre, metodo_pago, "
                        + "subtotal, impuesto, total, estado, codigo_pedido, fecha_expiracion) "
                        + "VALUES (?, ?, ?, 'Socio IT', 'Efectivo', 10.00, 0, 10.00, ?, ?, ?)",
                gimnasio, "IT-" + codigo, sucursalId, estado, codigo, expira);
    }

    private UUID crearSucursal(UUID gimnasio, String nombre) {
        return jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, ?, 'Managua', 50, '06:00', '22:00') RETURNING id", UUID.class, gimnasio, nombre);
    }

    private int crearTipo(UUID gimnasio, String nombre) {
        return jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, ?, 30, 25.00) RETURNING id", Integer.class, gimnasio, nombre);
    }

    private UUID crearCuenta(UUID gimnasio) {
        return jdbc.queryForObject("INSERT INTO cuentas_bancarias (gimnasio_id, banco, tipo_cuenta, numero_cuenta, titular, moneda) "
                + "VALUES (?, 'Banco IT', 'Ahorro', ?, 'Titular IT', 'NIO') RETURNING id", UUID.class, gimnasio, "IT-" + sufijo);
    }

    private UUID crearSocio(UUID gimnasio, UUID sucursalId, String alias) {
        UUID id = UUID.randomUUID();
        Integer rol = jdbc.queryForObject("SELECT id FROM roles WHERE nombre = 'ROLE_SOCIO'", Integer.class);
        jdbc.update("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo) VALUES (?, ?, ?, 'hash', ?, TRUE)",
                id, gimnasio, "it-ini-" + alias + "-" + UUID.randomUUID().toString().substring(0, 8) + "@integracion.test", rol);
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, estado_acceso, sucursal_id) VALUES (?, ?, 'Socio', ?, 'Activo', ?)",
                id, gimnasio, alias, sucursalId);
        usuarios.add(id);
        return id;
    }
}
