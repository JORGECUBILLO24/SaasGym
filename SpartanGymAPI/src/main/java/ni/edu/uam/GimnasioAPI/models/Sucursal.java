package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Entity
@Table(name = "sucursales")
public class Sucursal {
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = "gimnasio_id", nullable = false, updatable = false)
    private java.util.UUID gimnasioId;
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(nullable = false, length = 120)
    private String nombre;

    @Column(nullable = false, length = 255)
    private String ubicacion;

    @Column(length = 25)
    private String telefono;

    @Column(nullable = false)
    private Integer capacidad;

    @Column(name = "horario_apertura", nullable = false, length = 20)
    private String horarioApertura;

    @Column(name = "horario_cierre", nullable = false, length = 20)
    private String horarioCierre;

    /** Días que abre, en orden y separados por comas: «LU,MA,MI,JU,VI,SA» (ver V20). */
    @Column(name = "dias_atencion", nullable = false, length = 20)
    private String diasAtencion = ni.edu.uam.GimnasioAPI.util.HorarioSucursal.TODOS_LOS_DIAS;

    @Column(nullable = false, length = 30)
    private String estado = "Operativa";

    @Column(nullable = false)
    private boolean principal = false;

    @Column(name = "fecha_creacion", updatable = false)
    private LocalDateTime fechaCreacion = LocalDateTime.now();
}
