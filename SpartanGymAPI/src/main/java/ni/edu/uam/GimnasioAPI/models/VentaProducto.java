package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Data
@Entity
@Table(name = "ventas_productos")
public class VentaProducto {
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = "gimnasio_id", nullable = false, updatable = false)
    private java.util.UUID gimnasioId;
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(name = "numero_factura", nullable = false, unique = true, length = 40)
    private String numeroFactura;

    @Column(name = "cliente_eventual", nullable = false)
    private Boolean clienteEventual = false;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "socio_id")
    private Socio socio;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "sucursal_id", nullable = false)
    private Sucursal sucursal;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "vendedor_id")
    private Usuario vendedor;

    @Column(name = "cliente_nombre", nullable = false, length = 150)
    private String clienteNombre;

    @Column(name = "cliente_documento", length = 80)
    private String clienteDocumento;

    @Column(name = "metodo_pago", nullable = false, length = 50)
    private String metodoPago;

    @Column(name = "moneda_pago", length = 10)
    private String monedaPago;

    @Column(name = "tipo_cambio", precision = 10, scale = 4)
    private BigDecimal tipoCambio;

    @Column(name = "monto_recibido", precision = 10, scale = 2)
    private BigDecimal montoRecibido;

    @Column(name = "monto_recibido_convertido", precision = 10, scale = 2)
    private BigDecimal montoRecibidoConvertido;

    @Column(precision = 10, scale = 2)
    private BigDecimal cambio;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal subtotal;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal impuesto;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal total;

    @Column(length = 255)
    private String observaciones;

    @Column(name = "fecha_creacion", updatable = false)
    private LocalDateTime fechaCreacion = LocalDateTime.now();

    /** Completada, Pendiente (pedido de la app sin pagar), Cancelada o Anulada. */
    @Column(nullable = false, length = 20)
    private String estado = "Completada";

    /** Código que el socio muestra en recepción para pagar y retirar su pedido. */
    @Column(name = "codigo_pedido", unique = true, length = 12)
    private String codigoPedido;

    @Column(name = "referencia_pago", length = 80)
    private String referenciaPago;

    @Column(name = "fecha_validacion")
    private LocalDateTime fechaValidacion;

    @Column(name = "validado_por", length = 150)
    private String validadoPor;

    @OneToMany(mappedBy = "venta", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    private List<VentaProductoDetalle> detalles = new ArrayList<>();

    @Column(name = "anulada_en")
    private LocalDateTime anuladaEn;

    @Column(name = "anulada_por", length = 150)
    private String anuladaPor;

    @Column(name = "anulada_motivo", length = 255)
    private String anuladaMotivo;

    /** Al anularla: false si es de antes de V39 y no consta qué salió del inventario. */
    @Column(name = "stock_devuelto")
    private Boolean stockDevuelto;

    /** Hasta cuándo un pedido pendiente aparta el stock; al vencer se cancela solo. */
    @Column(name = "fecha_expiracion")
    private LocalDateTime fechaExpiracion;

    /** Lo que salió del inventario (ver VentaProductoReserva). */
    @OneToMany(mappedBy = "venta", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private List<VentaProductoReserva> reservas = new ArrayList<>();
}
