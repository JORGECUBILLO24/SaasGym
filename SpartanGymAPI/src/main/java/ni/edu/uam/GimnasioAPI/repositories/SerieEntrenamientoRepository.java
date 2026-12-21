package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.SerieEntrenamiento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface SerieEntrenamientoRepository extends JpaRepository<SerieEntrenamiento, UUID> {
}
