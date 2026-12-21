package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Una ida a entrenar una rutina. El id lo genera el celular. Las filas las escribe solo
 * {@link ni.edu.uam.GimnasioAPI.repositories.EscrituraEntrenamientoRepository}.
 */
@Data
@Entity
@Table(name = "sesiones_entrenamiento")
public class SesionEntrenamiento {
    @org.hibernate.annotations.TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    private UUID id;

    @Column(name = "socio_id", nullable = false, updatable = false)
    private UUID socioId;

    /** Nulo si la rutina se borró, o si la que llegó no existe o no es de este socio. */
    @Column(name = "rutina_id")
    private UUID rutinaId;

    @Column(name = "rutina_nombre", length = 140)
    private String rutinaNombre;

    @Column(name = "iniciada_en", nullable = false)
    private Instant iniciadaEn;

    /** Día del gimnasio en que empezó, aunque termine pasada la medianoche. */
    @Column(nullable = false)
    private LocalDate fecha;

    @Column(name = "creada_en", nullable = false)
    private Instant creadaEn;
}
