package ni.edu.uam.GimnasioAPI.models;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.persistence.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.UUID;

@Data
@Entity
@Table(name = "movimientos_financieros")
public class MovimientoFinanciero {
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = "gimnasio_id", nullable = false, updatable = false)
    private java.util.UUID gimnasioId;
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(nullable = false, length = 150)
    private String concepto;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal monto;

    @Column(nullable = false, length = 20)
    private String tipo;

    @Column(nullable = false, length = 50)
    private String metodo;

    @Column(nullable = false, length = 80)
    private String categoria;

    @Column(nullable = false, length = 120)
    private String usuario;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "sucursal_id")
    private Sucursal sucursal;

    /** La venta de la que salió; null si se anotó a mano. */
    @JsonIgnore
    @Column(name = "venta_id", updatable = false)
    private UUID ventaId;

    @JsonIgnore
    @Column(name = "anulado_en")
    private LocalDateTime anuladoEn;

    @JsonIgnore
    @Column(name = "anulado_por", length = 150)
    private String anuladoPor;

    @JsonIgnore
    @Column(name = "anulado_motivo", length = 255)
    private String anuladoMotivo;

    /** En la hora del servidor (UTC en Render). */
    @JsonIgnore
    @Column(name = "fecha_transaccion", updatable = false)
    private LocalDateTime fechaTransaccion = LocalDateTime.now();

    /** Con su zona, para que la web la muestre en la hora del gimnasio y no con la fecha del día siguiente. */
    @JsonProperty("fechaTransaccion")
    public Instant momentoDeLaTransaccion() {
        return fechaTransaccion == null ? null : fechaTransaccion.atZone(ZoneId.systemDefault()).toInstant();
    }
}
