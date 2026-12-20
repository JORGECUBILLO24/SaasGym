package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

/** Recompensa que el admin define para una racha de asistencia (ver V16). */
@Data
@Entity
@Table(name = "recompensas_racha")
public class RecompensaRacha {
    @org.hibernate.annotations.TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private Integer dias;
    @Column(nullable = false, length = 80)
    private String titulo;
    @Column(length = 300)
    private String descripcion;
    /** DESCUENTO (con porcentaje), PREMIO o MENSAJE. */
    @Column(nullable = false, length = 20)
    private String tipo;
    private Integer porcentaje;
    @Column(nullable = false)
    private Boolean activa = true;
    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();
}
