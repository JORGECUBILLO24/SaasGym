package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;
import org.hibernate.annotations.TenantId;

import java.time.Instant;
import java.util.UUID;

@Data
@Entity
@Table(name = "mensajes_conversacion")
public class MensajeConversacion {
    @TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "conversacion_id", nullable = false)
    private Conversacion conversacion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "autor_id", nullable = false)
    private Usuario autor;

    @Column(name = "autor_rol", nullable = false, length = 30)
    private String autorRol;

    @Column(nullable = false, length = 1000)
    private String texto;

    @Column(name = "enviado_en", nullable = false)
    private Instant enviadoEn = Instant.now();

    @Column(name = "leido_en")
    private Instant leidoEn;
}
