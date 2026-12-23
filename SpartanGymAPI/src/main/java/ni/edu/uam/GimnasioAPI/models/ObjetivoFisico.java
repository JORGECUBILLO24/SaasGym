package ni.edu.uam.GimnasioAPI.models;

import ni.edu.uam.GimnasioAPI.util.MetricasCorporales;
import jakarta.persistence.*;
import lombok.Data;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Objetivo físico del socio: datos iniciales, objetivo elegido y resultados. La foto no se
 * guarda (ver V15); solo lo que la IA observó en ella, que es lo que ve el entrenador.
 */
@Data
@Entity
@Table(name = "objetivos_fisicos")
public class ObjetivoFisico {
    @org.hibernate.annotations.TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "socio_id", nullable = false, updatable = false)
    private UUID socioId;

    /** Hora del gimnasio, no del servidor (UTC en Render). */
    @Column(nullable = false, updatable = false)
    private LocalDateTime fecha = LocalDateTime.now(FechaNegocio.zona());

    @Column(nullable = false, length = 20)
    private String objetivo;

    @Column(name = "altura_cm", nullable = false)
    private Double alturaCm;
    @Column(name = "peso_kg", nullable = false)
    private Double pesoKg;
    @Column(nullable = false)
    private Integer edad;
    @Column(nullable = false, length = 10)
    private String sexo;
    @Column(nullable = false, length = 20)
    private String actividad;
    @Column(name = "brazo_cm")
    private Double brazoCm;
    @Column(name = "cintura_cm")
    private Double cinturaCm;

    @Column(nullable = false)
    private Double imc;
    @Column(name = "categoria_imc", nullable = false, length = 80)
    private String categoriaImc;
    @Column(name = "indice_cintura_altura")
    private Double indiceCinturaAltura;
    @Column(name = "grasa_corporal_pct", nullable = false)
    private Double grasaCorporalPct;
    @Column(name = "metodo_grasa", nullable = false, length = 10)
    private String metodoGrasa;
    @Column(name = "grasa_foto_pct")
    private Double grasaFotoPct;
    @Column(name = "categoria_grasa", nullable = false, length = 40)
    private String categoriaGrasa;
    @Column(name = "masa_magra_kg", nullable = false)
    private Double masaMagraKg;
    @Column(name = "metabolismo_basal_kcal", nullable = false)
    private Integer metabolismoBasalKcal;
    @Column(name = "gasto_diario_kcal", nullable = false)
    private Integer gastoDiarioKcal;
    @Column(name = "calorias_objetivo_kcal", nullable = false)
    private Integer caloriasObjetivoKcal;
    @Column(name = "proteina_g", nullable = false)
    private Integer proteinaG;
    @Column(name = "carbohidratos_g", nullable = false)
    private Integer carbohidratosG;
    @Column(name = "grasas_g", nullable = false)
    private Integer grasasG;

    @Column(name = "con_foto", nullable = false)
    private Boolean conFoto = false;
    /** JSON con observaciones y zonas a priorizar que la IA vio en la foto. */
    @Column(name = "analisis_foto", columnDefinition = "TEXT")
    private String analisisFoto;

    /** Las metas que se pueden mostrar; null si con ese IMC no corresponde ninguna. */
    public MetricasCorporales.Metas metas() {
        var guardadas = new MetricasCorporales.Metas(caloriasObjetivoKcal, proteinaG, carbohidratosG, grasasG);
        return imc == null || gastoDiarioKcal == null ? guardadas
                : MetricasCorporales.metas(imc, gastoDiarioKcal, guardadas);
    }
}
