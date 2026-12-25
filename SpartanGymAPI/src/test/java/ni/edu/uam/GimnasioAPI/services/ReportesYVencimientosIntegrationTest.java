package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.ReporteGeneradoResponse;
import ni.edu.uam.GimnasioAPI.dto.ReporteResumenResponse;
import ni.edu.uam.GimnasioAPI.integracion.IntegracionPostgresBase;
import ni.edu.uam.GimnasioAPI.schedulers.MembresiaScheduler;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reportes y vencimiento automático contra un PostgreSQL real. Las consultas agregadas (COUNT,
 * SUM, GROUP BY hora) solo se validan contra la base; el "reclamo" de cada membresía depende de
 * cómo PostgreSQL serializa dos UPDATE sobre la misma fila; y el aislamiento por gimnasio
 * (@TenantId) tiene que alcanzar también a esas consultas nuevas.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class ReportesYVencimientosIntegrationTest extends IntegracionPostgresBase {

    @Autowired private ReporteService reporteService;
    @Autowired private MembresiaScheduler scheduler;
    @Autowired private VencimientoMembresiaService vencimientoService;
    @Autowired private JdbcTemplate jdbc;
    // Sin correo real en pruebas.
    @MockitoBean private NotificacionService notificacionService;

    private final List<UUID> usuarios = new ArrayList<>();
    private UUID gimnasioB;
    private UUID sucursalId;
    private UUID otraSucursalId;
    private UUID sucursalGimnasioB;
    private UUID socioVencido;
    private UUID socioVigente;
    private UUID socioOtraSucursal;
    private UUID socioOtroGimnasio;
    private int tipoId;
    private int tipoGimnasioB;

    @BeforeEach
    void preparar() {
        cobrarEnCordobas();
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        gimnasioB = UUID.randomUUID();
        jdbc.update("INSERT INTO gimnasios (id, nombre_comercial, correo, slug) VALUES (?, ?, ?, ?)",
                gimnasioB, "Gym B " + sufijo, "b-" + sufijo + "@integracion.test", "gym-b-" + sufijo);

        sucursalId = crearSucursal(gimnasioPruebasId, "Sucursal IT reportes");
        otraSucursalId = crearSucursal(gimnasioPruebasId, "Otra sucursal IT");
        sucursalGimnasioB = crearSucursal(gimnasioB, "Sucursal del gimnasio B");
        tipoId = crearTipo(gimnasioPruebasId, "Plan IT rep " + sufijo);
        tipoGimnasioB = crearTipo(gimnasioB, "Plan IT B " + sufijo);

        LocalDate hoy = FechaNegocio.hoy();
        socioVencido = crearSocio(gimnasioPruebasId, sucursalId, "vencido");
        socioVigente = crearSocio(gimnasioPruebasId, sucursalId, "vigente");
        socioOtraSucursal = crearSocio(gimnasioPruebasId, otraSucursalId, "otra");
        socioOtroGimnasio = crearSocio(gimnasioB, sucursalGimnasioB, "gymb");

        crearMembresia(gimnasioPruebasId, tipoId, socioVencido, hoy.minusDays(1), new BigDecimal("25.00"));
        crearMembresia(gimnasioPruebasId, tipoId, socioVigente, hoy, new BigDecimal("30.00")); // vence HOY: sigue vigente
        crearMembresia(gimnasioPruebasId, tipoId, socioOtraSucursal, hoy.minusDays(3), new BigDecimal("999.00"));
        crearMembresia(gimnasioB, tipoGimnasioB, socioOtroGimnasio, hoy.minusDays(2), new BigDecimal("5000.00"));

        jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora) VALUES "
                        + "(?, ?, ?::timestamp), (?, ?, ?::timestamp), (?, ?, ?::timestamp)",
                // Las horas se guardan en UTC (como en Render); el gimnasio las ve en hora de Managua (UTC-6).
                gimnasioPruebasId, socioVigente, hoy + " 13:10:00",   // 07:10 en Managua
                gimnasioPruebasId, socioVigente, hoy + " 13:40:00",   // 07:40 en Managua
                gimnasioPruebasId, socioVencido, hoy + " 18:00:00");  // 12:00 en Managua
        jdbc.update("INSERT INTO movimientos_financieros (gimnasio_id, concepto, monto, tipo, metodo, categoria, usuario, sucursal_id) "
                        + "VALUES (?, 'Venta IT', 10.00, 'ingreso', 'Efectivo', 'Ventas', 'it', ?), "
                        + "(?, 'Luz IT', 15.00, 'gasto', 'Efectivo', 'Servicios', 'it', ?)",
                gimnasioPruebasId, sucursalId, gimnasioPruebasId, sucursalId);
    }

    @AfterEach
    void limpiar() {
        for (UUID socio : List.of(socioVencido, socioVigente, socioOtraSucursal, socioOtroGimnasio)) {
            jdbc.update("DELETE FROM notificaciones WHERE usuario_id = ?", socio);
            jdbc.update("DELETE FROM asistencias WHERE socio_id = ?", socio);
            jdbc.update("DELETE FROM membresias_socio WHERE socio_id = ?", socio);
            jdbc.update("DELETE FROM pagos WHERE socio_id = ?", socio);
        }
        for (UUID usuario : usuarios) {
            jdbc.update("DELETE FROM socios WHERE usuario_id = ?", usuario);
            jdbc.update("DELETE FROM usuarios WHERE id = ?", usuario);
        }
        jdbc.update("DELETE FROM movimientos_financieros WHERE sucursal_id IN (?, ?)", sucursalId, otraSucursalId);
        jdbc.update("DELETE FROM sucursales WHERE id IN (?, ?, ?)", sucursalId, otraSucursalId, sucursalGimnasioB);
        jdbc.update("DELETE FROM tipos_membresia WHERE id IN (?, ?)", tipoId, tipoGimnasioB);
        jdbc.update("DELETE FROM gimnasios WHERE id = ?", gimnasioB);
    }

    @Test
    void elResumenPorSucursalCuentaYSumaSoloEsaSucursal() {
        ReporteResumenResponse resumen = reporteService.obtenerResumen(sucursalId.toString());

        assertThat(resumen.getTotalSocios()).isEqualTo(2);
        // El socio vencido ayer sigue "Activa" hasta el proceso nocturno, pero la entrada ya no lo deja pasar: no cuenta.
        assertThat(resumen.getMembresiasActivas()).isEqualTo(1);
        assertThat(resumen.getAsistenciasRegistradas()).isEqualTo(3);
        // 25 + 30 de pagos confirmados + 10 de ingreso operativo; el de 999 es de otra sucursal.
        assertThat(resumen.getIngresosTotales()).isEqualByComparingTo("65.00");
    }

    @Test
    void elResumenSinSucursalNoIncluyeDatosDeOtroGimnasio() {
        BigDecimal antes = reporteService.obtenerResumen(null).getIngresosTotales();
        jdbc.update("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago, estado) VALUES (?, ?, 777.00, 'Efectivo', 'Confirmado')",
                gimnasioB, socioOtroGimnasio);

        ReporteResumenResponse despues = reporteService.obtenerResumen(null);

        // El pago nuevo es del gimnasio B: el total del gimnasio de pruebas no cambia.
        assertThat(despues.getIngresosTotales()).isEqualByComparingTo(antes);
    }

    @Test
    void elReporteDeAsistenciaCalculaLaHoraPicoEnLaBase() {
        ReporteGeneradoResponse reporte = reporteService.generar("asi", sucursalId.toString());

        assertThat(reporte.getRows()).contains(
                List.of("Hora pico de ingresos", "07:00 hrs", "Hora con más check-ins registrados"));
    }

    @Test
    void laHoraPicoSeCuentaEnLaZonaDelGimnasioAunqueElServidorEsteEnUtc() {
        // Render corre en UTC: un ingreso a las 19:00 de Managua se guarda como 01:00 del día siguiente.
        java.util.TimeZone original = java.util.TimeZone.getDefault();
        java.time.Clock relojDelGimnasio = java.time.Clock.system(java.time.ZoneId.of("America/Managua"));
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("UTC"));
            FechaNegocio.usarReloj(relojDelGimnasio);
            String manana = FechaNegocio.hoy().plusDays(1).toString();
            jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora) VALUES "
                            + "(?, ?, ?::timestamp), (?, ?, ?::timestamp), (?, ?, ?::timestamp)",
                    gimnasioPruebasId, socioVigente, manana + " 01:00:00",
                    gimnasioPruebasId, socioVigente, manana + " 01:20:00",
                    gimnasioPruebasId, socioVencido, manana + " 01:40:00");

            ReporteGeneradoResponse reporte = reporteService.generar("asi", sucursalId.toString());

            // Las 3 de la 1:00 UTC son las 19 h del gimnasio; las de las 07:xx UTC son la 1 h.
            assertThat(reporte.getRows()).contains(
                    List.of("Hora pico de ingresos", "19:00 hrs", "Hora con más check-ins registrados"));
            assertThat(reporte.getRows()).doesNotContain(
                    List.of("Hora pico de ingresos", "01:00 hrs", "Hora con más check-ins registrados"));
        } finally {
            java.util.TimeZone.setDefault(original);
            FechaNegocio.restablecer();
        }
    }

    @Test
    void laHoraPicoSinSucursalNoCuentaLasAsistenciasDeOtroGimnasio() {
        for (int i = 0; i < 5; i++) {
            jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora) VALUES (?, ?, ?::timestamp)",
                    gimnasioB, socioOtroGimnasio, FechaNegocio.hoy() + " 21:00:00");
        }

        ReporteGeneradoResponse reporte = reporteService.generar("asi", null);

        // Con 5 ingresos a las 15 h (21:00 UTC) el gimnasio B ganaría la hora pico si se mezclaran.
        assertThat(reporte.getRows()).contains(
                List.of("Hora pico de ingresos", "07:00 hrs", "Hora con más check-ins registrados"));
    }

    @Test
    void elReporteFinancieroMuestraLosMovimientosDeLaSucursal() {
        ReporteGeneradoResponse reporte = reporteService.generar("fin", sucursalId.toString());

        assertThat(reporte.getSummary()).contains(List.of("Balance", "C$ 50.00")); // 55 + 10 - 15
        assertThat(reporte.getDetalles().get(0).getRows()).hasSize(2);
    }

    @Test
    void venceSoloLasMembresiasCuyoUltimoDiaYaPaso_enCadaGimnasio() {
        scheduler.verificarMembresiasVencidas();

        assertThat(estadoMembresia(socioVencido)).isEqualTo("Vencida");
        assertThat(estadoMembresia(socioVigente)).isEqualTo("Activa");
        assertThat(estadoMembresia(socioOtraSucursal)).isEqualTo("Vencida");
        assertThat(estadoMembresia(socioOtroGimnasio)).isEqualTo("Vencida");
        assertThat(jdbc.queryForObject("SELECT estado_acceso FROM socios WHERE usuario_id = ?", String.class, socioVencido))
                .isEqualTo("Inactivo");
    }

    @Test
    void dosReplicasALaVez_vencenYAvisanUnaSolaVez() {
        UUID membresia = jdbc.queryForObject("SELECT id FROM membresias_socio WHERE socio_id = ?", UUID.class, socioVencido);
        LocalDate hoy = FechaNegocio.hoy();
        UUID gimnasio = gimnasioPruebasId;

        CompletableFuture<Boolean> a = CompletableFuture.supplyAsync(() -> bajoTenant(gimnasio, () -> vencimientoService.vencer(gimnasio, membresia, hoy)));
        CompletableFuture<Boolean> b = CompletableFuture.supplyAsync(() -> bajoTenant(gimnasio, () -> vencimientoService.vencer(gimnasio, membresia, hoy)));

        assertThat(List.of(a.join(), b.join())).containsExactlyInAnyOrder(true, false);
        // Solo la llamada que ganó el UPDATE avisa al socio.
        org.mockito.Mockito.verify(notificacionService, org.mockito.Mockito.times(1))
                .registrarNotificacion(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.eq("alerta"),
                        org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString());
    }

    private static <T> T bajoTenant(UUID gimnasio, java.util.function.Supplier<T> accion) {
        TenantContext.setTenant(gimnasio);
        try {
            return accion.get();
        } finally {
            TenantContext.clear();
        }
    }

    private String estadoMembresia(UUID socio) {
        return jdbc.queryForObject("SELECT estado FROM membresias_socio WHERE socio_id = ?", String.class, socio);
    }

    private UUID crearSucursal(UUID gimnasio, String nombre) {
        return jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, ?, 'Managua', 50, '06:00', '22:00') RETURNING id", UUID.class, gimnasio, nombre);
    }

    private int crearTipo(UUID gimnasio, String nombre) {
        return jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, ?, 30, 25.00) RETURNING id", Integer.class, gimnasio, nombre);
    }

    private UUID crearSocio(UUID gimnasio, UUID sucursal, String alias) {
        UUID id = UUID.randomUUID();
        Integer rol = jdbc.queryForObject("SELECT id FROM roles WHERE nombre = 'ROLE_SOCIO'", Integer.class);
        jdbc.update("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo) VALUES (?, ?, ?, 'hash', ?, TRUE)",
                id, gimnasio, "it-rep-" + alias + "-" + UUID.randomUUID().toString().substring(0, 8) + "@integracion.test", rol);
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, estado_acceso, sucursal_id) VALUES (?, ?, 'Socio', ?, 'Activo', ?)",
                id, gimnasio, alias, sucursal);
        usuarios.add(id);
        return id;
    }

    private void crearMembresia(UUID gimnasio, int tipo, UUID socio, LocalDate vence, BigDecimal monto) {
        UUID pago = jdbc.queryForObject("INSERT INTO pagos (sucursal_id, gimnasio_id, socio_id, monto, metodo_pago, estado) "
                + "SELECT sucursal_id, ?, usuario_id, ?, 'Efectivo', 'Confirmado' FROM socios WHERE usuario_id = ? RETURNING id", UUID.class, gimnasio, monto, socio);
        jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, ?, ?, 'Activa')", gimnasio, socio, tipo, pago, vence.minusDays(30), vence);
    }
}
