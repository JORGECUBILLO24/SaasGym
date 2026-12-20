package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

/** El horario del gimnasio (uno por gimnasio): días que abre, horas y meses en que rige (ver V21). */
@Data
@Entity
@Table(name = "horario_general")
public class HorarioGeneral {
    @org.hibernate.annotations.TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    /** «LU,MA,MI,JU,VI,SA», en orden de la semana. */
    @Column(name = "dias_semana", nullable = false, length = 20)
    private String diasSemana;

    @Column(name = "hora_apertura", nullable = false)
    private LocalTime horaApertura;

    @Column(name = "hora_cierre", nullable = false)
    private LocalTime horaCierre;

    /** «2026-12,2027-01», en orden. */
    @Column(nullable = false, length = 800)
    private String meses;

    @Column(name = "actualizado_en", nullable = false)
    private LocalDateTime actualizadoEn = LocalDateTime.now();
}
