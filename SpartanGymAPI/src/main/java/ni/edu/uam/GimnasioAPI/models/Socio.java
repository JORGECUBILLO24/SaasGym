package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;
import java.util.UUID;

@Data
@Entity
@Table(name = "socios")
public class Socio {
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = "gimnasio_id", nullable = false, updatable = false)
    private java.util.UUID gimnasioId;

    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @OneToOne
    @MapsId // Le dice a Spring que comparta la misma llave primaria (UUID) con la tabla Usuario
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false, length = 100)
    private String nombres;

    @Column(nullable = false, length = 100)
    private String apellidos;

    @Column(length = 20)
    private String telefono;

    /** Única por gimnasio (índice ux_socios_gimnasio_cedula). Se guarda normalizada. */
    @Column(length = 20)
    private String cedula;

    @Column(length = 200)
    private String direccion;

    @Column(name = "estado_acceso", length = 20)
    private String estadoAcceso = "Inactivo";

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "sucursal_id")
    private Sucursal sucursal;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "tipo_membresia_siguiente_id")
    private TipoMembresia tipoMembresiaSiguiente;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "entrenador_asignado_id")
    private Personal entrenadorAsignado;

    /** Mientras hoy esté entre las dos (incluidas), su membresía está congelada y no entra. */
    @Column(name = "congelado_desde")
    private java.time.LocalDate congeladoDesde;

    @Column(name = "congelado_hasta")
    private java.time.LocalDate congeladoHasta;

    public boolean congeladoEl(java.time.LocalDate dia) {
        return congeladoDesde != null && congeladoHasta != null && !dia.isBefore(congeladoDesde) && !dia.isAfter(congeladoHasta);
    }

    /** El asignado, si sigue siendo entrenador: para el socio, cualquier otro es no tener. */
    public Personal entrenadorVigente() {
        return entrenadorAsignado != null && entrenadorAsignado.esEntrenador() ? entrenadorAsignado : null;
    }
}
