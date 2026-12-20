package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Comida del diario del socio: nombre, hora, calorías y los ingredientes que la componen. */
@Data
@Entity
@Table(name = "comidas_registradas")
public class ComidaRegistrada {
    @org.hibernate.annotations.TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "socio_id", nullable = false, updatable = false)
    private UUID socioId;

    /** Día del gimnasio (no UTC): lo que comí hoy coincide con el día del socio. */
    @Column(nullable = false)
    private LocalDate fecha = FechaNegocio.hoy();

    @Column(name = "creado_en", nullable = false, updatable = false)
    private LocalDateTime creadoEn = LocalDateTime.now(FechaNegocio.zona());

    @Column(nullable = false, length = 120)
    private String nombre;
    @Column(nullable = false)
    private Boolean pesada = false;
    @Column(name = "con_foto", nullable = false)
    private Boolean conFoto = false;
    @Column(name = "calorias_kcal", nullable = false)
    private Integer caloriasKcal;
    @Column(name = "proteina_g", nullable = false)
    private Double proteinaG;
    @Column(name = "carbohidratos_g", nullable = false)
    private Double carbohidratosG;
    @Column(name = "grasas_g", nullable = false)
    private Double grasasG;

    @OneToMany(mappedBy = "comida", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    @OrderBy("orden ASC")
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<IngredienteComida> ingredientes = new ArrayList<>();

    public void agregar(IngredienteComida ingrediente) {
        ingrediente.setComida(this);
        ingredientes.add(ingrediente);
    }
}
