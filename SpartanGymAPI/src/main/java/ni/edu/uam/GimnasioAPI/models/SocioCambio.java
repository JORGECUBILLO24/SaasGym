package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

/**
 * HU-08 CA3: una edición de los datos de un socio. Guarda quién la hizo, cuándo y qué campos
 * cambiaron (solo los nombres, no los valores, para no copiar datos personales).
 */
@Data
@Entity
@Table(name = "socio_cambios")
public class SocioCambio {
    @org.hibernate.annotations.TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(name = "socio_id", nullable = false, updatable = false)
    private UUID socioId;

    @Column(name = "actor_id", updatable = false)
    private UUID actorId;

    @Column(name = "actor_email", nullable = false, length = 100, updatable = false)
    private String actorEmail;

    @Column(nullable = false, length = 200, updatable = false)
    private String campos;

    /** Instante exacto (con zona): el servidor corre en UTC y la web lo muestra en hora local. */
    @Column(nullable = false, updatable = false)
    private Instant fecha = Instant.now();
}
