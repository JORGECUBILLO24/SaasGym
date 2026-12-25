package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Entity
@Table(name = "pagos")
public class Pago {
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = "gimnasio_id", nullable = false, updatable = false)
    private java.util.UUID gimnasioId;
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "socio_id", nullable = false)
    private Socio socio;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal monto;

    @Column(name = "metodo_pago", nullable = false, length = 50)
    private String metodoPago;

    @Column(name = "numero_factura", length = 40)
    private String numeroFactura;

    @Column(name = "fecha_transaccion", updatable = false)
    private LocalDateTime fechaTransaccion = LocalDateTime.now();

    @Column(name = "estado", nullable = false, length = 20)
    private String estado = "Confirmado";

    /** Descuento por racha aplicado en este cobro (null si no hubo). monto ya lo descuenta. */
    @Column(name = "descuento_porcentaje")
    private Integer descuentoPorcentaje;

    @Column(name = "descuento_monto", precision = 10, scale = 2)
    private BigDecimal descuentoMonto;

    @Column(name = "descuento_motivo", length = 120)
    private String descuentoMotivo;

    /** Donde se cobró: si el socio cambia de sucursal, el dinero no se mueve con él. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sucursal_id", updatable = false)
    @lombok.ToString.Exclude
    @lombok.EqualsAndHashCode.Exclude
    private Sucursal sucursal;

    /** Correo de quien lo cobró; null en los pagos de antes de V39. */
    @Column(name = "cobrado_por", updatable = false, length = 150)
    private String cobradoPor;

    @Column(name = "anulado_en")
    private LocalDateTime anuladoEn;

    @Column(name = "anulado_por", length = 150)
    private String anuladoPor;

    @Column(name = "anulado_motivo", length = 255)
    private String anuladoMotivo;

    @PrePersist
    void ponerSucursal() {
        if (sucursal == null && socio != null) {
            sucursal = socio.getSucursal();
        }
    }
}
