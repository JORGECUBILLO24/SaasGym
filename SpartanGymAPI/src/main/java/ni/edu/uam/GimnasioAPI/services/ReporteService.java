package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.InicioAdminResponse;
import ni.edu.uam.GimnasioAPI.dto.ReporteGeneradoResponse;
import ni.edu.uam.GimnasioAPI.dto.ReporteResumenResponse;
import ni.edu.uam.GimnasioAPI.dto.ReporteTablaResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.*;
import ni.edu.uam.GimnasioAPI.repositories.*;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.TramoMes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class ReporteService {

    private static final Map<String, String> TITULOS = Map.of(
            "fin", "Reporte Financiero Consolidado",
            "soc", "Análisis de socios y retención",
            "inv", "Auditoría de inventario y stock",
            "asi", "Control de Asistencia y Horarios"
    );

    private final SocioRepository socioRepository;
    private final MembresiaSocioRepository membresiaSocioRepository;
    private final PagoRepository pagoRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final MovimientoFinancieroRepository movimientoRepository;
    private final ProductoInventarioRepository productoRepository;
    private final VentaProductoRepository ventaRepository;
    private final ConfiguracionAppService configuracionAppService;
    private final SolicitudPagoMembresiaRepository solicitudPagoRepository;

    private static final String CONFIRMADO = "Confirmado";
    private static final String COMPLETADA = "Completada";
    private static final List<String> ESTADOS_ABANDONO = List.of("Vencida", "Cancelada");
    /** Días hacia atrás (sin contar hoy) en que se miran los vencimientos para la tasa de renovación. */
    static final int DIAS_RENOVACION = 30;

    @Transactional(readOnly = true)
    public ReporteResumenResponse obtenerResumen(String sucursalHeader) {
        UUID sucursalId = sucursal(sucursalHeader);
        long totalSocios = contarSocios(sucursalId);
        long membresiasActivas = contarSociosConAcceso(sucursalId);
        long asistencias = contarAsistencias(sucursalId);

        BigDecimal ingresos = sumarPagosConfirmados(sucursalId).add(sumarMovimientos("ingreso", sucursalId));
        BigDecimal gastos = sumarMovimientos("gasto", sucursalId);

        double tasaRetencion = totalSocios == 0 ? 0 : (membresiasActivas * 100.0) / totalSocios;
        double margenNeto = ingresos.compareTo(BigDecimal.ZERO) == 0
                ? 0
                : ingresos.subtract(gastos).multiply(BigDecimal.valueOf(100))
                        .divide(ingresos, 1, RoundingMode.HALF_UP)
                        .doubleValue();

        return ReporteResumenResponse.builder()
                .totalSocios(totalSocios)
                .membresiasActivas(membresiasActivas)
                .asistenciasRegistradas(asistencias)
                .ingresosTotales(ingresos)
                .tasaRetencion(redondear(tasaRetencion))
                .margenNeto(margenNeto)
                .build();
    }

    /**
     * Inicio del administrador. Los meses y días son los del gimnasio (FechaNegocio), no los del
     * servidor: las fechas guardadas en hora del servidor se comparan contra la medianoche del
     * gimnasio convertida a esa hora (ver TramoMes).
     */
    @Transactional(readOnly = true)
    public InicioAdminResponse obtenerInicio(String sucursalHeader) {
        UUID sucursalId = sucursal(sucursalHeader);
        LocalDate hoy = FechaNegocio.hoy();
        TramoMes tramo = TramoMes.hasta(hoy);

        BigDecimal ingresosMes = sumarIngresosEntre(tramo.desdeEnServidor(), tramo.hastaEnServidor(), sucursalId);
        BigDecimal gastosMes = sumarMovimientosEntre("gasto", tramo.desdeEnServidor(), tramo.hastaEnServidor(), sucursalId);
        BigDecimal ingresosAnterior = sumarIngresosEntre(tramo.desdeAnteriorEnServidor(), tramo.hastaAnteriorEnServidor(), sucursalId);

        // Vencimientos de los últimos 30 días, sin hoy: una membresía que vence hoy sigue vigente.
        LocalDate desde = hoy.minusDays(DIAS_RENOVACION);
        LocalDate hasta = hoy.minusDays(1);
        long vencieron = porSucursal(sucursalId,
                () -> membresiaSocioRepository.contarSociosConVencimientoEntre(desde, hasta),
                id -> membresiaSocioRepository.contarSociosConVencimientoEntre(desde, hasta, id));
        long renovaron = porSucursal(sucursalId,
                () -> membresiaSocioRepository.contarSociosQueRenovaron(desde, hasta, hoy),
                id -> membresiaSocioRepository.contarSociosQueRenovaron(desde, hasta, hoy, id));

        LocalDateTime ahoraServidor = LocalDateTime.now(); // fecha_expiracion se guarda en hora del servidor
        return InicioAdminResponse.builder()
                .ingresosMes(ingresosMes)
                .gastosMes(gastosMes)
                .margenMes(margen(ingresosMes, gastosMes))
                .ingresosTramoAnterior(ingresosAnterior)
                .inicioTramoAnterior(tramo.inicioAnterior())
                .finTramoAnterior(tramo.finAnterior())
                .variacionIngresos(variacion(ingresosMes, ingresosAnterior))
                .sociosConVencimiento(vencieron)
                .sociosRenovados(renovaron)
                .tasaRenovacion(vencieron == 0 ? null : redondear(renovaron * 100.0 / vencieron))
                .transferenciasPorValidar(porSucursal(sucursalId,
                        () -> solicitudPagoRepository.countByEstado(SolicitudPagoMembresia.PENDIENTE),
                        id -> solicitudPagoRepository.countByEstadoAndSocio_Sucursal_Id(SolicitudPagoMembresia.PENDIENTE, id)))
                .pedidosPorRetirar(porSucursal(sucursalId,
                        () -> ventaRepository.contarPedidosPorRetirar(ahoraServidor),
                        id -> ventaRepository.contarPedidosPorRetirar(ahoraServidor, id)))
                .build();
    }

    /** Cambio % de actual contra anterior; null si anterior es 0 (no hay con qué comparar). */
    static Double variacion(BigDecimal actual, BigDecimal anterior) {
        if (anterior == null || anterior.signum() == 0) {
            return null;
        }
        return actual.subtract(anterior).multiply(BigDecimal.valueOf(100))
                .divide(anterior, 1, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static double margen(BigDecimal ingresos, BigDecimal gastos) {
        return ingresos.signum() == 0
                ? 0
                : ingresos.subtract(gastos).multiply(BigDecimal.valueOf(100))
                        .divide(ingresos, 1, RoundingMode.HALF_UP)
                        .doubleValue();
    }

    @Transactional(readOnly = true)
    public ReporteGeneradoResponse generar(String tipo, String sucursalHeader) {
        UUID sucursalId = sucursal(sucursalHeader);
        String tipoNormalizado = tipo == null || tipo.isBlank() ? "fin" : tipo.toLowerCase(Locale.ROOT);
        Object nombreConfigurado = configuracionAppService.obtener().get("gymName");
        String nombreGimnasio = nombreConfigurado instanceof String nombre && !nombre.isBlank()
                ? nombre.trim()
                : "Gimnasio";
        String titulo = TITULOS.getOrDefault(tipoNormalizado, "Reporte Operativo " + nombreGimnasio);
        ReporteContenido contenido = contenido(tipoNormalizado, sucursalId);

        return ReporteGeneradoResponse.builder()
                .id("REP-" + FechaNegocio.ahora().getYear() + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT))
                .titulo(titulo + " (Generado)")
                .tipo(tipoNormalizado)
                .formato("PDF")
                .fecha(FechaNegocio.ahora().format(DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm", new Locale("es", "ES"))))
                .tamano("Datos API")
                .headers(contenido.headers())
                .rows(contenido.rows())
                .summary(contenido.summary())
                .detalles(contenido.detalles())
                .build();
    }

    private ReporteContenido contenido(String tipo, UUID sucursalId) {
        return switch (tipo) {
            case "soc" -> reporteSocios(sucursalId);
            case "inv" -> reporteInventario(sucursalId);
            case "asi" -> reporteAsistencia(sucursalId);
            default -> reporteFinanzas(sucursalId);
        };
    }

    private ReporteContenido reporteFinanzas(UUID sucursalId) {
        long cantidadPagos = porSucursal(sucursalId,
                () -> pagoRepository.countByEstado(CONFIRMADO),
                id -> pagoRepository.countByEstadoAndSucursal_Id(CONFIRMADO, id));
        BigDecimal pagosMembresia = sumarPagosConfirmados(sucursalId);

        BigDecimal ingresosMovimientos = sumarMovimientos("ingreso", sucursalId);
        BigDecimal gastos = sumarMovimientos("gasto", sucursalId);
        BigDecimal neto = pagosMembresia.add(ingresosMovimientos).subtract(gastos);

        List<MovimientoFinanciero> movimientos = porSucursal(sucursalId,
                movimientoRepository::findTop12ByAnuladoEnIsNullOrderByFechaTransaccionDesc,
                movimientoRepository::findTop12BySucursal_IdAndAnuladoEnIsNullOrderByFechaTransaccionDesc);

        return new ReporteContenido(
                List.of("Categoría", "Cantidad", "Total", "Detalle"),
                List.of(
                        List.of("Pagos de membresía", String.valueOf(cantidadPagos), money(pagosMembresia), "Pagos registrados en caja"),
                        List.of("Ingresos operativos", String.valueOf(contarMovimientos("ingreso", sucursalId)), money(ingresosMovimientos), "Incluye venta de productos"),
                        List.of("Gastos operativos", String.valueOf(contarMovimientos("gasto", sucursalId)), money(gastos), "Movimientos administrativos"),
                        List.of("Balance neto", "Corte actual", money(neto), "Ingresos menos gastos")
                ),
                List.of(
                        List.of("Ingresos totales", money(pagosMembresia.add(ingresosMovimientos))),
                        List.of("Gastos", money(gastos)),
                        List.of("Balance", money(neto))
                ),
                List.of(ReporteTablaResponse.builder()
                        .titulo("Movimientos recientes")
                        .headers(List.of("Concepto", "Tipo", "Método", "Monto", "Sucursal"))
                        .rows(movimientos.stream()
                                .map(m -> List.of(
                                        valor(m.getConcepto()),
                                        valor(m.getTipo()),
                                        valor(m.getMetodo()),
                                        money(m.getMonto()),
                                        m.getSucursal() != null ? m.getSucursal().getNombre() : "Sin sucursal"
                                ))
                                .toList())
                        .build())
        );
    }

    private ReporteContenido reporteSocios(UUID sucursalId) {
        long totalSocios = contarSocios(sucursalId);
        long membresiasActivas = contarSociosConAcceso(sucursalId);
        long sinMembresia = Math.max(totalSocios - membresiasActivas, 0);
        long renovadas = contarMembresias("Renovada", sucursalId);
        long abandonos = porSucursal(sucursalId,
                () -> membresiaSocioRepository.countByEstadoIn(ESTADOS_ABANDONO),
                id -> membresiaSocioRepository.countByEstadoInAndSocio_Sucursal_Id(ESTADOS_ABANDONO, id));

        long asistencias = contarAsistencias(sucursalId);
        String tasaAsistencia = totalSocios == 0 ? "0%" : redondear((double) asistencias / totalSocios * 100) + "%";

        return new ReporteContenido(
                List.of("Métrica", "Resultado", "Detalle"),
                List.of(
                        List.of("Socios registrados", String.valueOf(totalSocios), "Cuentas tipo socio"),
                        List.of("Membresías activas", String.valueOf(membresiasActivas), "Acceso activo"),
                        List.of("Sin membresía activa", String.valueOf(sinMembresia), "Requieren seguimiento")
                ),
                List.of(
                        List.of("Total socios", String.valueOf(totalSocios)),
                        List.of("Activos", String.valueOf(membresiasActivas)),
                        List.of("Retención", redondear(totalSocios == 0 ? 0 : membresiasActivas * 100.0 / totalSocios) + "%")
                ),
                List.of(ReporteTablaResponse.builder()
                        .titulo("Detalles de socios y retención")
                        .headers(List.of("Métrica", "Cantidad / valor", "Descripción"))
                        .rows(List.of(
                                List.of("Altas de nuevos socios", String.valueOf(totalSocios), "Socios inscritos históricamente"),
                                List.of("Membresías renovadas", String.valueOf(renovadas), "Membresías procesadas como renovación"),
                                List.of("Abandonos", String.valueOf(abandonos), "Suma de membresías vencidas o canceladas"),
                                List.of("Tasas de asistencia", tasaAsistencia, "Promedio de check-ins vs Total de socios")
                        ))
                        .build())
        );
    }

    private ReporteContenido reporteInventario(UUID sucursalId) {
        // El listado de productos es el contenido del reporte, así que se trae entero, pero
        // ya filtrado por sucursal en la base.
        List<ProductoInventario> productos = porSucursal(sucursalId,
                productoRepository::findAll,
                productoRepository::findBySucursal_Id);

        long alertas = productos.stream().filter(p -> p.getDisponible() <= 5).count();
        BigDecimal valorInventario = productos.stream()
                .map(p -> p.getPrecio().multiply(BigDecimal.valueOf(p.getDisponible())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long facturas = porSucursal(sucursalId,
                () -> ventaRepository.countByEstadoIgnoreCase(COMPLETADA),
                id -> ventaRepository.countByEstadoIgnoreCaseAndSucursal_Id(COMPLETADA, id));
        List<VentaProducto> ventasRecientes = porSucursal(sucursalId,
                () -> ventaRepository.findTop12ByEstadoIgnoreCaseOrderByFechaCreacionDesc(COMPLETADA),
                id -> ventaRepository.findTop12ByEstadoIgnoreCaseAndSucursal_IdOrderByFechaCreacionDesc(COMPLETADA, id));

        return new ReporteContenido(
                List.of("Producto", "Categoría", "Stock", "Precio", "Sucursal"),
                productos.stream()
                        .map(p -> List.of(
                                valor(p.getNombre()),
                                valor(p.getCategoria()),
                                String.valueOf(p.getDisponible()),
                                money(p.getPrecio()),
                                p.getSucursal() != null ? p.getSucursal().getNombre() : "Sin sucursal"
                        ))
                        .toList(),
                List.of(
                        List.of("Productos", String.valueOf(productos.size())),
                        List.of("Alertas stock", String.valueOf(alertas)),
                        List.of("Valor inventario", money(valorInventario)),
                        List.of("Facturas producto", String.valueOf(facturas))
                ),
                List.of(ReporteTablaResponse.builder()
                        .titulo("Ventas de productos recientes")
                        .headers(List.of("Factura", "Cliente", "Sucursal", "Total"))
                        .rows(ventasRecientes.stream()
                                .map(v -> List.of(
                                        valor(v.getNumeroFactura()),
                                        valor(v.getClienteNombre()),
                                        v.getSucursal() != null ? v.getSucursal().getNombre() : "Sin sucursal",
                                        money(v.getTotal())
                                ))
                                .toList())
                        .build())
        );
    }

    private ReporteContenido reporteAsistencia(UUID sucursalId) {
        long asistenciasCount = contarAsistencias(sucursalId);

        List<Object[]> porHora = porSucursal(sucursalId,
                () -> asistenciaRepository.conteoPorHora(),
                id -> asistenciaRepository.conteoPorHora(id));
        String horaPicoStr = porHora.isEmpty()
                ? "N/A"
                : String.format("%02d:00 hrs", ((Number) porHora.get(0)[0]).intValue());

        long totalSocios = contarSocios(sucursalId);
        long membresiasActivas = contarSociosConAcceso(sucursalId);

        return new ReporteContenido(
                List.of("Métrica", "Resultado", "Detalle"),
                List.of(
                        List.of("Asistencias registradas", String.valueOf(asistenciasCount), "Check-ins guardados"),
                        List.of("Socios registrados", String.valueOf(totalSocios), "Base actual"),
                        List.of("Membresías activas", String.valueOf(membresiasActivas), "Acceso habilitado"),
                        List.of("Hora pico de ingresos", horaPicoStr, "Hora con más check-ins registrados")
                ),
                List.of(
                        List.of("Check-ins", String.valueOf(asistenciasCount)),
                        List.of("Socios", String.valueOf(totalSocios))
                ),
                List.of()
        );
    }

    // --- Consultas agregadas: se cuenta y suma en PostgreSQL en vez de cargar tablas completas ---

    /**
     * El header X-Sucursal-Id es solo el filtro elegido en la interfaz (estos reportes ya están
     * limitados a dirección). Vacío = todas las sucursales; un valor que no es UUID se rechaza
     * en vez de devolver un reporte en ceros que parece real.
     */
    public static UUID sucursal(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(header.trim());
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("La sucursal seleccionada no es válida.");
        }
    }

    private static <T> T porSucursal(UUID sucursalId, Supplier<T> todas, Function<UUID, T> deUna) {
        return sucursalId == null ? todas.get() : deUna.apply(sucursalId);
    }

    private long contarSocios(UUID sucursalId) {
        return porSucursal(sucursalId, socioRepository::count, socioRepository::countBySucursal_Id);
    }

    /** Socios que hoy pueden entrar con el QR (no es lo mismo que membresías en estado Activa). */
    private long contarSociosConAcceso(UUID sucursalId) {
        var hoy = FechaNegocio.hoy();
        return porSucursal(sucursalId,
                () -> membresiaSocioRepository.contarSociosConAcceso(hoy),
                id -> membresiaSocioRepository.contarSociosConAcceso(hoy, id));
    }

    private long contarMembresias(String estado, UUID sucursalId) {
        return porSucursal(sucursalId,
                () -> membresiaSocioRepository.countByEstado(estado),
                id -> membresiaSocioRepository.countByEstadoAndSocio_Sucursal_Id(estado, id));
    }

    private long contarAsistencias(UUID sucursalId) {
        return porSucursal(sucursalId, asistenciaRepository::count, asistenciaRepository::countBySocio_Sucursal_Id);
    }

    private BigDecimal sumarPagosConfirmados(UUID sucursalId) {
        return porSucursal(sucursalId, pagoRepository::sumMontoTotal, pagoRepository::sumMontoConfirmadoPorSucursal);
    }

    private BigDecimal sumarMovimientos(String tipo, UUID sucursalId) {
        return porSucursal(sucursalId,
                () -> movimientoRepository.sumMontoPorTipo(tipo),
                id -> movimientoRepository.sumMontoPorTipo(tipo, id));
    }

    private BigDecimal sumarIngresosEntre(LocalDateTime desde, LocalDateTime hasta, UUID sucursalId) {
        BigDecimal pagos = porSucursal(sucursalId,
                () -> pagoRepository.sumMontoConfirmadoEntre(desde, hasta),
                id -> pagoRepository.sumMontoConfirmadoEntre(desde, hasta, id));
        return pagos.add(sumarMovimientosEntre("ingreso", desde, hasta, sucursalId));
    }

    private BigDecimal sumarMovimientosEntre(String tipo, LocalDateTime desde, LocalDateTime hasta, UUID sucursalId) {
        return porSucursal(sucursalId,
                () -> movimientoRepository.sumMontoPorTipoEntre(tipo, desde, hasta),
                id -> movimientoRepository.sumMontoPorTipoEntre(tipo, desde, hasta, id));
    }

    private long contarMovimientos(String tipo, UUID sucursalId) {
        return porSucursal(sucursalId,
                () -> movimientoRepository.countByTipoIgnoreCaseAndAnuladoEnIsNull(tipo),
                id -> movimientoRepository.countByTipoIgnoreCaseAndSucursal_IdAndAnuladoEnIsNull(tipo, id));
    }

    private double redondear(double valor) {
        return BigDecimal.valueOf(valor).setScale(1, RoundingMode.HALF_UP).doubleValue();
    }

    private String money(BigDecimal valor) {
        String moneda = configuracionAppService.monedaActual();
        return ni.edu.uam.GimnasioAPI.util.FormatoMoneda.formato(valor, moneda);
    }

    private String valor(String texto) {
        return texto == null || texto.isBlank() ? "N/A" : texto;
    }

    private record ReporteContenido(
            List<String> headers,
            List<List<String>> rows,
            List<List<String>> summary,
            List<ReporteTablaResponse> detalles
    ) {
    }
}
