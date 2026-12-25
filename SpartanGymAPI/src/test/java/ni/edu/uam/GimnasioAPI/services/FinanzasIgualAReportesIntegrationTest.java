package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.controllers.FinanzaController;
import ni.edu.uam.GimnasioAPI.dto.InicioAdminResponse;
import ni.edu.uam.GimnasioAPI.dto.MovimientoFinancieroRequest;
import ni.edu.uam.GimnasioAPI.dto.MovimientoFinancieroResponse;
import ni.edu.uam.GimnasioAPI.integracion.IntegracionPostgresBase;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.test.context.support.WithMockUser;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.TimeZone;
import java.util.UUID;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Finanzas y Reportes miran el mismo dinero: para la misma sucursal y el mismo periodo dan el mismo
 * total. El servidor va en UTC, como en Render, y el gimnasio en 2032 para no mezclarse con otras pruebas.
 */
@WithMockUser(roles = "ADMIN")
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class FinanzasIgualAReportesIntegrationTest extends IntegracionPostgresBase {

    @Autowired private FinanzaController finanzas;
    @Autowired private ReporteService reportes;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private EntityManagerFactory fabrica;

    private TimeZone zonaOriginal;
    private UUID gimnasioB;
    private UUID centro;
    private UUID norte;
    private UUID sucursalB;
    private UUID socioCentro;
    private UUID socioNorte;
    private UUID socioB;
    private final List<UUID> extras = new ArrayList<>();

    @BeforeEach
    void preparar() {
        zonaOriginal = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        FechaNegocio.usarReloj(Clock.fixed(
                LocalDate.of(2032, 12, 21).atTime(12, 0).atZone(ZoneId.of("America/Managua")).toInstant(), ZoneId.of("America/Managua")));
        gimnasioB = crearGimnasio();
        centro = sucursal(gimnasioPruebasId, "Centro IT");
        norte = sucursal(gimnasioPruebasId, "Norte IT");
        sucursalB = sucursal(gimnasioB, "Sucursal B IT");
        socioCentro = socio(gimnasioPruebasId, centro, "Ana", "Centro");
        socioNorte = socio(gimnasioPruebasId, norte, "Beto", "Norte");
        socioB = socio(gimnasioB, sucursalB, "Otro", "Gimnasio");

        pago(gimnasioPruebasId, socioCentro, "800.50", "Confirmado", "2032-12-10 15:00:00");
        pago(gimnasioPruebasId, socioCentro, "300.25", "Confirmado", "2032-12-01 02:00:00"); // 30-nov 20:00 en Managua
        pago(gimnasioPruebasId, socioCentro, "999.00", "Pendiente", "2032-12-11 15:00:00");
        pago(gimnasioPruebasId, socioCentro, "777.00", "Rechazado", "2032-12-11 15:00:00");
        pago(gimnasioPruebasId, socioNorte, "450.00", "Confirmado", "2032-12-12 15:00:00");
        pago(gimnasioB, socioB, "5000.00", "Confirmado", "2032-12-12 15:00:00");
        movimiento(centro, "ingreso", "120.10", "Venta de productos", "2032-12-13 15:00:00");
        movimiento(centro, "gasto", "60.35", "Servicios", "2032-12-14 15:00:00");
        movimiento(norte, "gasto", "40.00", "Mantenimiento", "2032-12-15 15:00:00");
        movimiento(null, "gasto", "15.00", "Servicios", "2032-12-16 15:00:00");
    }

    @AfterEach
    void limpiar() {
        TimeZone.setDefault(zonaOriginal);
        FechaNegocio.restablecer();
        for (UUID extra : extras) {
            jdbc.update("DELETE FROM pagos WHERE socio_id = ?", extra);
            jdbc.update("DELETE FROM socios WHERE usuario_id = ?", extra);
            jdbc.update("DELETE FROM usuarios WHERE id = ?", extra);
        }
        jdbc.update("DELETE FROM pagos WHERE socio_id IN (?, ?, ?)", socioCentro, socioNorte, socioB);
        jdbc.update("DELETE FROM movimientos_financieros WHERE sucursal_id IN (?, ?) OR concepto = 'Finanzas IT'", centro, norte);
        jdbc.update("DELETE FROM socios WHERE usuario_id IN (?, ?, ?)", socioCentro, socioNorte, socioB);
        jdbc.update("DELETE FROM usuarios WHERE id IN (?, ?, ?)", socioCentro, socioNorte, socioB);
        jdbc.update("DELETE FROM sucursales WHERE id IN (?, ?, ?)", centro, norte, sucursalB);
        jdbc.update("DELETE FROM gimnasios WHERE id = ?", gimnasioB);
    }

    @Test
    void sinSucursalYEnCadaSucursal_elTotalEsElDeReportes() {
        for (UUID sucursal : new UUID[]{null, centro, norte}) {
            List<MovimientoFinancieroResponse> lista = listar(sucursal);
            String filtro = sucursal == null ? null : sucursal.toString();

            assertThat(suma(lista, "ingreso", m -> true))
                    .isEqualByComparingTo(reportes.obtenerResumen(filtro).getIngresosTotales());
            assertThat(balance(lista)).isEqualByComparingTo(balanceDeReportes(filtro));
        }
        assertThat(balance(listar(centro))).isEqualByComparingTo("1160.50"); // 800.50 + 300.25 + 120.10 - 60.35
        assertThat(balance(listar(norte))).isEqualByComparingTo("410.00");
    }

    @Test
    void enElMismoMes_elTotalEsElDelInicio() {
        YearMonth diciembre = YearMonth.of(2032, 12);
        for (UUID sucursal : new UUID[]{null, centro, norte}) {
            List<MovimientoFinancieroResponse> lista = listar(sucursal);
            InicioAdminResponse inicio = reportes.obtenerInicio(sucursal == null ? null : sucursal.toString());
            Predicate<MovimientoFinancieroResponse> delMes = m -> YearMonth.from(m.fechaTransaccion()).equals(diciembre);

            assertThat(suma(lista, "ingreso", delMes)).isEqualByComparingTo(inicio.getIngresosMes());
            assertThat(suma(lista, "gasto", delMes)).isEqualByComparingTo(inicio.getGastosMes());
        }
    }

    @Test
    void elPagoConfirmadoSaleComoIngresoDeMembresia_conLaHoraDelGimnasio() {
        List<MovimientoFinancieroResponse> membresias = listar(centro).stream()
                .filter(m -> "Membresía".equals(m.categoria())).toList();

        assertThat(membresias).extracting(MovimientoFinancieroResponse::monto)
                .containsExactly(new BigDecimal("800.50"), new BigDecimal("300.25"));
        MovimientoFinancieroResponse deNoche = membresias.get(1);
        assertThat(deNoche.tipo()).isEqualTo("ingreso");
        assertThat(deNoche.concepto()).isEqualTo("Membresía de Ana Centro");
        assertThat(deNoche.fechaTransaccion()).hasToString("2032-11-30T20:00-06:00");
    }

    @Test
    void leerFinanzasNoCopiaLosPagosAMovimientos() {
        Long antes = jdbc.queryForObject("SELECT count(*) FROM movimientos_financieros", Long.class);
        listar(null);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM movimientos_financieros", Long.class)).isEqualTo(antes);
    }

    @Test
    void masSociosConPagosNoSonMasConsultas() {
        Statistics estadisticas = fabrica.unwrap(SessionFactory.class).getStatistics();
        estadisticas.setStatisticsEnabled(true);
        try {
            for (UUID sucursal : new UUID[]{null, centro}) {
                long antes = consultas(estadisticas, sucursal);
                UUID nuevo = socio(gimnasioPruebasId, centro, "Nuevo", "Socio");
                extras.add(nuevo);
                pago(gimnasioPruebasId, nuevo, "10.00", "Confirmado", "2032-12-17 15:00:00");
                assertThat(consultas(estadisticas, sucursal)).isEqualTo(antes);
            }
        } finally {
            estadisticas.setStatisticsEnabled(false);
        }
    }

    private long consultas(Statistics estadisticas, UUID sucursal) {
        estadisticas.clear();
        listar(sucursal);
        return estadisticas.getPrepareStatementCount();
    }

    @Test
    void loQueSeAnotaConUnaSucursalElegidaQuedaEnElla() {
        MovimientoFinancieroRequest gasto = new MovimientoFinancieroRequest();
        gasto.setConcepto("Finanzas IT");
        gasto.setMonto(new BigDecimal("10.00"));
        gasto.setTipo("gasto");
        gasto.setMetodo("Efectivo");
        gasto.setCategoria("Servicios");

        finanzas.crear(gasto, null, norte.toString());

        assertThat(balance(listar(norte))).isEqualByComparingTo("400.00").isEqualByComparingTo(balanceDeReportes(norte.toString()));
        assertThat(balance(listar(centro))).isEqualByComparingTo("1160.50");
    }

    private List<MovimientoFinancieroResponse> listar(UUID sucursal) {
        return finanzas.listar(sucursal == null ? null : sucursal.toString()).getBody();
    }

    private static BigDecimal suma(List<MovimientoFinancieroResponse> lista, String tipo, Predicate<MovimientoFinancieroResponse> cuales) {
        return lista.stream().filter(m -> tipo.equals(m.tipo())).filter(cuales)
                .map(MovimientoFinancieroResponse::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal balance(List<MovimientoFinancieroResponse> lista) {
        return suma(lista, "ingreso", m -> true).subtract(suma(lista, "gasto", m -> true));
    }

    /** El balance que imprime el reporte financiero: «C$ 1,160.50» o «- C$ 5.00». */
    private BigDecimal balanceDeReportes(String sucursal) {
        String texto = reportes.generar("fin", sucursal).getSummary().stream()
                .filter(fila -> "Balance".equals(fila.get(0))).findFirst().orElseThrow().get(1);
        return new BigDecimal(texto.replaceAll("[^0-9.-]", ""));
    }

    private UUID sucursal(UUID gimnasio, String nombre) {
        return jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, ?, 'Managua', 50, '06:00', '22:00') RETURNING id", UUID.class, gimnasio, nombre);
    }

    private UUID socio(UUID gimnasio, UUID sucursal, String nombres, String apellidos) {
        UUID id = crearCuenta(gimnasio, "ROLE_SOCIO").id();
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, estado_acceso, sucursal_id) "
                + "VALUES (?, ?, ?, ?, 'Activo', ?)", id, gimnasio, nombres, apellidos, sucursal);
        return id;
    }

    private void pago(UUID gimnasio, UUID socio, String monto, String estado, String fecha) {
        jdbc.update("INSERT INTO pagos (sucursal_id, gimnasio_id, socio_id, monto, metodo_pago, estado, fecha_transaccion) "
                + "SELECT sucursal_id, ?, usuario_id, ?, 'Efectivo', ?, ?::timestamp FROM socios WHERE usuario_id = ?", gimnasio, new BigDecimal(monto), estado, fecha, socio);
    }

    private void movimiento(UUID sucursal, String tipo, String monto, String categoria, String fecha) {
        jdbc.update("INSERT INTO movimientos_financieros (gimnasio_id, concepto, monto, tipo, metodo, categoria, usuario, sucursal_id, fecha_transaccion) "
                + "VALUES (?, 'Finanzas IT', ?, ?, 'Efectivo', ?, 'it', ?, ?::timestamp)",
                gimnasioPruebasId, new BigDecimal(monto), tipo, categoria, sucursal, fecha);
    }
}
