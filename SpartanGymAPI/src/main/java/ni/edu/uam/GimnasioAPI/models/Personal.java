package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.*;
import lombok.Data;

import java.util.UUID;

@Data
@Entity
@Table(name = "personal")
public class Personal {
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = "gimnasio_id", nullable = false, updatable = false)
    private java.util.UUID gimnasioId;
    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @OneToOne(fetch = FetchType.LAZY)
    @MapsId
    @JoinColumn(name = "usuario_id")
    private Usuario usuario;

    @Column(nullable = false, length = 100)
    private String nombres;

    @Column(nullable = false, length = 100)
    private String apellidos;

    @Column(length = 20)
    private String telefono;

    @Column(length = 100)
    private String especialidad;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "sucursal_id")
    private Sucursal sucursal;

    /** El puesto que limita lo que puede hacer dentro de su rol; null si puede todo lo del rol. */
    @Column(name = "puesto_id")
    private UUID puestoId;

    /** El personal cambia de rol: solo quien hoy es entrenador puede atender socios. */
    public boolean esEntrenador() {
        return usuario != null && "ROLE_ENTRENADOR".equals(usuario.nombreRol());
    }
}
