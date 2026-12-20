package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

/** El código vigente para verificar el correo de una cuenta nueva (solo su hash; ver V22). */
@Data
@Entity
@Table(name = "codigos_verificacion_correo")
public class CodigoVerificacionCorreo {
    @org.hibernate.annotations.TenantId
    @Column(name = "gimnasio_id", nullable = false, updatable = false)
    private UUID gimnasioId;

    @Id
    @Column(name = "usuario_id")
    private UUID usuarioId;

    @Column(name = "codigo_hash", nullable = false, length = 64)
    private String codigoHash;

    @Column(name = "expira_en", nullable = false)
    private LocalDateTime expiraEn;

    @Column(nullable = false)
    private int intentos;

    @Column(name = "enviado_en", nullable = false)
    private LocalDateTime enviadoEn;
}
