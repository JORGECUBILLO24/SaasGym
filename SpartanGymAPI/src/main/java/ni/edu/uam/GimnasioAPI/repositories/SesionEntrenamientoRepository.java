package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.SesionEntrenamiento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SesionEntrenamientoRepository extends JpaRepository<SesionEntrenamiento, UUID> {
}
