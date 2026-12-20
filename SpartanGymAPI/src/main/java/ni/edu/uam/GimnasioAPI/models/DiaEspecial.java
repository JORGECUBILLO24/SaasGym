package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

/**
 * Un día que se sale del horario general: cerrado, o abierto con otro horario, con una nota
 * opcional que ve el socio (ver V21). Un día cerrado no cuenta como falta para la racha.
 */
@Data
@Entity
@Table(name = "dias_especiales")
public class DiaEspecial {
    @org.hibernate.annotations.TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private LocalDate fecha;

    @Column(nullable = false)
    private boolean cerrado;

    @Column(name = "hora_apertura")
    private LocalTime horaApertura;

    @Column(name = "hora_cierre")
    private LocalTime horaCierre;

    @Column(length = 200)
    private String nota;

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn = LocalDateTime.now();
}
