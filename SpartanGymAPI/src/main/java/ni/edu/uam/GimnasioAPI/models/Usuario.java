package ni.edu.uam.GimnasioAPI.models;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.Data;
import lombok.ToString;
import org.hibernate.annotations.Fetch;

import java.time.LocalDateTime;
import java.util.UUID;

// Guarda solo lo que cambió: así, cambiar la foto o el correo mientras otro cierra las sesiones de
// esta cuenta no vuelve a escribir auth_version con el valor viejo.
@org.hibernate.annotations.DynamicUpdate
@Data
@Entity
@Table(name = "usuarios")
public class Usuario {
    @org.hibernate.annotations.TenantId
    @jakarta.persistence.Column(name = "gimnasio_id", nullable = false, updatable = false)
    private java.util.UUID gimnasioId;
    @Id
    @GeneratedValue(strategy = GenerationType.AUTO)
    private UUID id;

    @Column(unique = true, nullable = false, length = 100)
    private String email;

    // Nunca debe salir en un JSON ni en un log: varias entidades (Asistencia, Socio, ...)
    // arrastran a Usuario y se serializaban enteras, con el hash incluido.
    @JsonIgnore
    @ToString.Exclude
    @Column(name = "password_hash", nullable = false, length = 255)
    private String passwordHash;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "rol_id", nullable = false)
    private Rol rol;

    private Boolean activo = true;

    @Column(name = "foto_url", columnDefinition = "TEXT")
    private String fotoUrl;

    /**
     * Sube cada vez que cambia la contraseña: los JWT llevan este número y uno con un valor
     * viejo se rechaza, así cambiar la clave cierra todas las sesiones abiertas.
     */
    @JsonIgnore
    @ToString.Exclude
    @Column(name = "auth_version", nullable = false)
    private Integer authVersion = 0;

    /**
     * El rol con el que trabaja esta cuenta. El de superadmin solo vale en la plataforma: dentro de
     * un gimnasio cuenta como su administrador.
     *
     * <p>Decide lo que puede hacer quien actúa. Para saber si alguien puede tocar esta cuenta se
     * mira su rol real, {@code getRol()}: a un superadmin no lo gestiona ningún administrador.
     */
    public String nombreRol() {
        if (rol == null || rol.getNombre() == null) {
            return "";
        }
        boolean superadminEnGimnasio = "ROLE_SUPERADMIN".equals(rol.getNombre()) && !Gimnasio.PLATAFORMA_ID.equals(gimnasioId);
        return superadminEnGimnasio ? "ROLE_ADMIN" : rol.getNombre();
    }

    /** Invalida todas las sesiones emitidas hasta ahora. */
    public void cerrarSesionesAbiertas() {
        authVersion = (authVersion == null ? 0 : authVersion) + 1;
    }

    /** La contraseña la puso otra persona (administración): se exige cambiarla al entrar. */
    @JsonIgnore
    @Column(name = "debe_cambiar_password", nullable = false)
    private Boolean debeCambiarPassword = false;

    /**
     * El dueño del correo lo confirmó con el código que le enviamos (o entrando con Google). Las
     * cuentas que se crean solas desde la web nacen sin verificar y no pueden entrar hasta hacerlo;
     * las que crea el personal del gimnasio y las anteriores a V22 ya cuentan como verificadas.
     */
    @JsonIgnore
    @Column(name = "correo_verificado", nullable = false)
    private Boolean correoVerificado = true;

    @Column(name = "fecha_creacion", updatable = false)
    private LocalDateTime fechaCreacion = LocalDateTime.now();
}
