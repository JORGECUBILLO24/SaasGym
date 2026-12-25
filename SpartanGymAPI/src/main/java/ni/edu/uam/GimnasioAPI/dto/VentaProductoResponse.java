package ni.edu.uam.GimnasioAPI.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.time.OffsetDateTime;

@Data
@Builder
public class VentaProductoResponse {
    private UUID id;
    private String numeroFactura;
    private Boolean clienteEventual;
    private UUID socioId;
    private String socio;
    private UUID sucursalId;
    private String sucursal;
    /** Solo en pedidos pendientes: hasta cuándo se guarda el stock. */
    private OffsetDateTime fechaExpiracion;
    private UUID vendedorId;
    private String vendedor;
    private String clienteNombre;
    private String clienteDocumento;
    private String metodoPago;
    private String monedaPago;
    private BigDecimal tipoCambio;
    private BigDecimal montoRecibido;
    private BigDecimal montoRecibidoConvertido;
    private BigDecimal cambio;
    private BigDecimal subtotal;
    private BigDecimal impuesto;
    private BigDecimal total;
    private String observaciones;
    private OffsetDateTime fechaCreacion;
    private String estado;
    private String codigoPedido;
    private String referenciaPago;
    private OffsetDateTime fechaValidacion;
    private String validadoPor;
    private OffsetDateTime anuladaEn;
    private String anuladaPor;
    private String anuladaMotivo;
    /** Solo en las anuladas: false si no constaba qué salió del inventario y hay que ajustarlo a mano. */
    private Boolean stockDevuelto;
    private List<FacturaDetalleResponse> detalles;
}
