package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;
import java.time.LocalDate;
import java.util.UUID;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

@Data
@Entity
@Table(name = "membresias_socio")
public class MembresiaSocio {
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = "gimnasio_id", nullable = false, updatable = false)
    private java.util.UUID gimnasioId;

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    // Ahora es ManyToOne: Un socio puede tener un historial de muchas membresías
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "socio_id", nullable = false)
    private Socio socio;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "tipo_membresia_id", nullable = false)
    private TipoMembresia tipoMembresia;

    /** Sin cobro si se importó: se pagó antes de usar el sistema. */
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pago_id")
    private Pago pago;

    @Column(name = "fecha_inicio", nullable = false)
    private LocalDate fechaInicio = FechaNegocio.hoy();

    @Column(name = "fecha_vencimiento", nullable = false)
    private LocalDate fechaVencimiento;

    @Column(length = 20)
    private String estado = "Activa";

    /** La que estaba vigente al cobrar esta: si el cobro se anula, vuelve. */
    @Column(name = "anterior_id")
    private UUID anteriorId;

    /** Era el cambio de plan que el socio había pedido. */
    @Column(name = "plan_pedido", nullable = false)
    private boolean planPedido;
}