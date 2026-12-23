package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Data;

import java.util.UUID;

/**
 * La página pública editada de un gimnasio. Su id ES el gimnasio: se busca y se guarda siempre con el
 * de TenantContext, nunca con uno que venga en la petición.
 */
@Data
@Entity
@Table(name = "paginas_gimnasio")
public class PaginaGimnasio {

    @Id
    @Column(name = "gimnasio_id")
    private UUID gimnasioId;

    @Column(name = "contenido_json", nullable = false, columnDefinition = "TEXT")
    private String contenidoJson;

    @Column(name = "fotos_json", nullable = false, columnDefinition = "TEXT")
    private String fotosJson;
}
