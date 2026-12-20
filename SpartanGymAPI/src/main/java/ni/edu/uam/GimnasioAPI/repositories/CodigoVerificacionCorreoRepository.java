package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.CodigoVerificacionCorreo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CodigoVerificacionCorreoRepository extends JpaRepository<CodigoVerificacionCorreo, UUID> {
}
