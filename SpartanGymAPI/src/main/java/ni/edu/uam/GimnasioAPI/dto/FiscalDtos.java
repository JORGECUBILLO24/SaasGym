package ni.edu.uam.GimnasioAPI.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public final class FiscalDtos {

    private FiscalDtos() {
    }

    /** revisado: el gimnasio dice que su contador revisó estos datos. Sin eso no se factura. */
    public record DatosFiscalesRequest(String razonSocial, String identificacion, String direccion, String telefono,
                                       String nombreImpuesto, String leyenda, String contador, Boolean revisado) {}

    public record DatosFiscales(String razonSocial, String identificacion, String direccion, String telefono,
                                String nombreImpuesto, String leyenda, String contador, OffsetDateTime revisadoEn, String revisadoPor) {}

    /** siguiente: por si el talonario ya venía empezado. Vacío, empieza en «desde». */
    public record SerieRequest(String serie, String autorizacion, Long desde, Long hasta, Long siguiente, LocalDate vence) {}

    /** aviso: por qué no se puede facturar o qué está por acabarse; null si todo va bien. */
    public record Serie(UUID sucursalId, String sucursal, String serie, String autorizacion, Long desde, Long hasta, Long siguiente,
                        LocalDate vence, long quedan, String aviso) {}

    /** @param tasa el porcentaje de impuesto que se aplica al cobrar; null si nunca se guardó, y entonces se cobra sin impuesto */
    public record Facturacion(DatosFiscales datos, List<Serie> series, BigDecimal tasa) {}

    public record EmitirRequest(UUID pagoId, UUID ventaId, String cliente, String clienteIdentificacion) {}

    public record Linea(String descripcion, int cantidad, BigDecimal precio, BigDecimal total) {}

    /** Quién facturó, tal como estaba ese día. */
    public record Emisor(String razonSocial, String identificacion, String direccion, String telefono, String nombreImpuesto,
                         String leyenda, String sucursal, Long rangoDesde, Long rangoHasta, LocalDate vence) {}

    public record Factura(UUID id, String serie, long numero, String autorizacion, UUID pagoId, UUID ventaId, String referencia,
                          UUID sucursalId, Emisor emisor, String cliente, String clienteIdentificacion, List<Linea> lineas,
                          BigDecimal subtotal, BigDecimal impuesto, BigDecimal total, String moneda, String metodoPago,
                          OffsetDateTime emitidaEn, String emitidaPor, OffsetDateTime anuladaEn, String anuladaPor, String anuladaMotivo) {}

    /** Lo que hace falta para facturar un cobro. factura: la que ya tiene, si tiene. */
    public record CobroPorFacturar(boolean sePuede, String motivo, String cliente, String clienteIdentificacion, Factura factura) {}
}
