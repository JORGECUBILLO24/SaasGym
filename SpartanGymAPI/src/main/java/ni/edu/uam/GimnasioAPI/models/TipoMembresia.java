package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;

import java.math.BigDecimal;

@Data
@Entity
@Table(name = "tipos_membresia")
public class TipoMembresia {
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = "gimnasio_id", nullable = false, updatable = false)
    private java.util.UUID gimnasioId;
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 50)
    private String nombre;

    @Column(name = "duracion_dias", nullable = false)
    private Integer duracionDias;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal precio;

    @Column(name = "imagen_url", columnDefinition = "TEXT")
    private String imagenUrl;

    @Column(columnDefinition = "TEXT")
    private String beneficios;

    /** Abre Comidas en la app. */
    @Column(name = "incluye_comidas", nullable = false)
    private boolean incluyeComidas;

    /** Abre la foto del estado físico en «Mi objetivo». Con medidas lo puede usar cualquiera. */
    @Column(name = "incluye_foto_fisico", nullable = false)
    private boolean incluyeFotoFisico;
}
