package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.HorarioGeneral;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface HorarioGeneralRepository extends JpaRepository<HorarioGeneral, UUID> {

    /** Nombra su gimnasio, además del filtro de Hibernate. */
    Optional<HorarioGeneral> findByGimnasioId(UUID gimnasioId);
}
