package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.ReporteGeneradoResponse;
import ni.edu.uam.GimnasioAPI.dto.ReporteResumenResponse;
import ni.edu.uam.GimnasioAPI.integracion.IntegracionPostgresBase;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.RolRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.TipoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.schedulers.MembresiaScheduler;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Reportes y vencimiento automático contra un PostgreSQL real: las consultas agregadas (COUNT,
 * SUM, GROUP BY hora) solo se pueden validar contra la base, y el "reclamo" de cada membresía
 * depende de cómo PostgreSQL serializa dos UPDATE sobre la misma fila.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class ReportesYVencimientosIntegrationTest extends IntegracionPostgresBase {

    @Autowired private ReporteService reporteService;
    @Autowired private MembresiaScheduler scheduler;
    @Autowired private VencimientoMembresiaService vencimientoService;
    @Autowired private RolRepository rolRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private SocioRepository socioRepository;
    @Autowired private TipoMembresiaRepository tipoMembresiaRepository;
    @Autowired private JdbcTemplate jdbc;

    private UUID sucursalId;
    private UUID otraSucursalId;
    private UUID socioVencido;
    private UUID socioVigente;
    private UUID socioOtraSucursal;
    private TipoMembresia tipo;

    @BeforeEach
    void preparar() {
        sucursalId = crearSucursal("Sucursal IT reportes");
        otraSucursalId = crearSucursal("Otra sucursal IT");

        TipoMembresia nuevo = new TipoMembresia();
        nuevo.setNombre("Plan IT rep " + UUID.randomUUID().toString().substring(0, 8));
        nuevo.setDuracionDias(30);
        nuevo.setPrecio(new BigDecimal("25.00"));
        tipo = tipoMembresiaRepository.save(nuevo);

        LocalDate hoy = FechaNegocio.hoy();
        socioVencido = crearSocio(sucursalId, "vencido");
        socioVigente = crearSocio(sucursalId, "vigente");
        socioOtraSucursal = crearSocio(otraSucursalId, "otra");

        crearMembresia(socioVencido, hoy.minusDays(1), new BigDecimal("25.00"));
        crearMembresia(socioVigente, hoy, new BigDecimal("30.00")); // vence HOY: sigue vigente
        crearMembresia(socioOtraSucursal, hoy.minusDays(3), new BigDecimal("999.00"));

        jdbc.update("INSERT INTO asistencias (socio_id, fecha_hora) VALUES (?, ?::timestamp), (?, ?::timestamp), (?, ?::timestamp)",
                socioVigente, hoy + " 07:10:00", socioVigente, hoy + " 07:40:00", socioVencido, hoy + " 18:00:00");
        jdbc.update("INSERT INTO movimientos_financieros (concepto, monto, tipo, metodo, categoria, usuario, sucursal_id) "
                        + "VALUES ('Venta IT', 10.00, 'ingreso', 'Efectivo', 'Ventas', 'it', ?), "
                        + "('Luz IT', 15.00, 'gasto', 'Efectivo', 'Servicios', 'it', ?)",
                sucursalId, sucursalId);
    }

    @AfterEach
    void limpiar() {
        for (UUID socio : List.of(socioVencido, socioVigente, socioOtraSucursal)) {
            jdbc.update("DELETE FROM notificaciones WHERE usuario_id = ?", socio);
            jdbc.update("DELETE FROM asistencias WHERE socio_id = ?", socio);
            jdbc.update("DELETE FROM membresias_socio WHERE socio_id = ?", socio);
            jdbc.update("DELETE FROM pagos WHERE socio_id = ?", socio);
            jdbc.update("DELETE FROM socios WHERE usuario_id = ?", socio);
            jdbc.update("DELETE FROM usuarios WHERE id = ?", socio);
        }
        jdbc.update("DELETE FROM movimientos_financieros WHERE sucursal_id IN (?, ?)", sucursalId, otraSucursalId);
        jdbc.update("DELETE FROM sucursales WHERE id IN (?, ?)", sucursalId, otraSucursalId);
        jdbc.update("DELETE FROM tipos_membresia WHERE id = ?", tipo.getId());
    }

    @Test
    void elResumenPorSucursalCuentaYSumaSoloEsaSucursal() {
        ReporteResumenResponse resumen = reporteService.obtenerResumen(sucursalId.toString());

        assertThat(resumen.getTotalSocios()).isEqualTo(2);
        assertThat(resumen.getMembresiasActivas()).isEqualTo(2);
        assertThat(resumen.getAsistenciasRegistradas()).isEqualTo(3);
        // 25 + 30 de pagos confirmados + 10 de ingreso operativo; el pago de 999 es de otra sucursal.
        assertThat(resumen.getIngresosTotales()).isEqualByComparingTo("65.00");
    }

    @Test
    void elReporteDeAsistenciaCalculaLaHoraPicoEnLaBase() {
        ReporteGeneradoResponse reporte = reporteService.generar("asi", sucursalId.toString());

        assertThat(reporte.getRows()).contains(
                List.of("Hora pico de ingresos", "07:00 hrs", "Hora con más check-ins registrados"));
    }

    @Test
    void elReporteFinancieroMuestraLosMovimientosDeLaSucursal() {
        ReporteGeneradoResponse reporte = reporteService.generar("fin", sucursalId.toString());

        assertThat(reporte.getSummary()).contains(List.of("Balance", "$50.00")); // 55 + 10 - 15
        assertThat(reporte.getDetalles().get(0).getRows()).hasSize(2);
    }

    @Test
    void venceSoloLasMembresiasCuyoUltimoDiaYaPaso() {
        scheduler.verificarMembresiasVencidas();

        assertThat(estadoMembresia(socioVencido)).isEqualTo("Vencida");
        assertThat(estadoMembresia(socioVigente)).isEqualTo("Activa");
        assertThat(estadoMembresia(socioOtraSucursal)).isEqualTo("Vencida");
        assertThat(jdbc.queryForObject("SELECT estado_acceso FROM socios WHERE usuario_id = ?", String.class, socioVencido))
                .isEqualTo("Inactivo");
    }

    @Test
    void dosReplicasALaVez_vencenYAvisanUnaSolaVez() {
        UUID membresia = jdbc.queryForObject("SELECT id FROM membresias_socio WHERE socio_id = ?", UUID.class, socioVencido);
        LocalDate hoy = FechaNegocio.hoy();

        CompletableFuture<Boolean> a = CompletableFuture.supplyAsync(() -> vencimientoService.vencer(membresia, hoy));
        CompletableFuture<Boolean> b = CompletableFuture.supplyAsync(() -> vencimientoService.vencer(membresia, hoy));

        assertThat(List.of(a.join(), b.join())).containsExactlyInAnyOrder(true, false);
        Integer avisos = jdbc.queryForObject("SELECT COUNT(*) FROM notificaciones WHERE usuario_id = ?", Integer.class, socioVencido);
        assertThat(avisos).isEqualTo(1);
    }

    private String estadoMembresia(UUID socio) {
        return jdbc.queryForObject("SELECT estado FROM membresias_socio WHERE socio_id = ?", String.class, socio);
    }

    private UUID crearSucursal(String nombre) {
        return jdbc.queryForObject("INSERT INTO sucursales (nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, 'Managua', 50, '06:00', '22:00') RETURNING id", UUID.class, nombre);
    }

    private UUID crearSocio(UUID sucursal, String alias) {
        Rol rol = rolRepository.findByNombre("ROLE_SOCIO").orElseGet(() -> {
            Rol nuevo = new Rol();
            nuevo.setNombre("ROLE_SOCIO");
            return rolRepository.save(nuevo);
        });
        Usuario usuario = new Usuario();
        usuario.setEmail("it-rep-" + alias + "-" + UUID.randomUUID().toString().substring(0, 8) + "@ejemplo.com");
        usuario.setPasswordHash("$2a$10$hash-de-prueba");
        usuario.setRol(rol);
        usuario = usuarioRepository.save(usuario);

        Socio socio = new Socio();
        socio.setUsuario(usuario);
        socio.setNombres("Socio");
        socio.setApellidos(alias);
        socio.setEstadoAcceso("Activo");
        socioRepository.save(socio);
        jdbc.update("UPDATE socios SET sucursal_id = ? WHERE usuario_id = ?", sucursal, usuario.getId());
        return usuario.getId();
    }

    private void crearMembresia(UUID socio, LocalDate vence, BigDecimal monto) {
        UUID pago = jdbc.queryForObject("INSERT INTO pagos (socio_id, monto, metodo_pago, estado) "
                + "VALUES (?, ?, 'Efectivo', 'Confirmado') RETURNING id", UUID.class, socio, monto);
        jdbc.update("INSERT INTO membresias_socio (socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, ?, 'Activa')", socio, tipo.getId(), pago, vence.minusDays(30), vence);
    }
}
