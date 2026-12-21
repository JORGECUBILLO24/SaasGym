package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Una serie hecha por el socio: peso y repeticiones. El id lo genera el celular. Las filas las
 * escribe solo {@link ni.edu.uam.GimnasioAPI.repositories.EscrituraEntrenamientoRepository}.
 */
@Data
@Entity
@Table(name = "series_entrenamiento")
public class SerieEntrenamiento {
    @org.hibernate.annotations.TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    private UUID id;

    @Column(name = "socio_id", nullable = false, updatable = false)
    private UUID socioId;

    @Column(name = "sesion_id", nullable = false, updatable = false)
    private UUID sesionId;

    @Column(name = "ejercicio_id", nullable = false, updatable = false)
    private Long ejercicioId;

    @Column(nullable = false)
    private Integer numero;

    /** Siempre en kilos; 0 significa "sin peso". */
    @Column(name = "peso_kg", nullable = false, precision = 6, scale = 2)
    private BigDecimal pesoKg;

    @Column(nullable = false)
    private Integer repeticiones;

    @Column(name = "realizada_en", nullable = false)
    private Instant realizadaEn;

    /** Empieza en 1 y sube con cada corrección. */
    @Column(nullable = false)
    private Integer revision;

    /** Borrado lógico: la fila queda para que un reintento atrasado no la reviva. */
    @Column(nullable = false)
    private boolean eliminada;

    @Column(name = "registrada_en", nullable = false)
    private Instant registradaEn;

    @Column(name = "actualizada_en", nullable = false)
    private Instant actualizadaEn;
}
