package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.util.UUID;

/** Un ingrediente de una comida, con la cantidad que confirmó el socio y su aporte. */
@Data
@Entity
@Table(name = "comida_ingredientes")
public class IngredienteComida {
    @org.hibernate.annotations.TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "comida_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private ComidaRegistrada comida;

    @Column(nullable = false)
    private Integer orden;
    @Column(nullable = false, length = 120)
    private String nombre;
    @Column(nullable = false)
    private Double cantidad;
    /** G (gramos) o UNIDAD (huevos, tortillas, rebanadas...). */
    @Column(nullable = false, length = 10)
    private String unidad;
    @Column(nullable = false)
    private Double gramos;
    @Column(name = "calorias_kcal", nullable = false)
    private Double caloriasKcal;
    @Column(name = "proteina_g", nullable = false)
    private Double proteinaG;
    @Column(name = "carbohidratos_g", nullable = false)
    private Double carbohidratosG;
    @Column(name = "grasas_g", nullable = false)
    private Double grasasG;
    /** USDA o ESTIMADO. */
    @Column(nullable = false, length = 10)
    private String fuente;
    /** Alimento de referencia en la base (descripción y fdcId de USDA). */
    @Column(length = 200)
    private String referencia;
}
