package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.SocioCambio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface SocioCambioRepository extends JpaRepository<SocioCambio, UUID> {
    List<SocioCambio> findTop20BySocioIdOrderByFechaDesc(UUID socioId);
}
