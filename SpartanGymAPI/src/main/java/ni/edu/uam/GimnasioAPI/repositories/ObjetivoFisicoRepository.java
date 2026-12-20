package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.ObjetivoFisico;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ObjetivoFisicoRepository extends JpaRepository<ObjetivoFisico, UUID> {

    Optional<ObjetivoFisico> findFirstBySocioIdOrderByFechaDesc(UUID socioId);

    List<ObjetivoFisico> findTop20BySocioIdOrderByFechaDesc(UUID socioId);
}
