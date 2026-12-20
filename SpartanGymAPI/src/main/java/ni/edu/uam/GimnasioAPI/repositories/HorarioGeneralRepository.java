package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.HorarioGeneral;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface HorarioGeneralRepository extends JpaRepository<HorarioGeneral, UUID> {

    /** Se filtra por gimnasio a mano: con el acceso raíz del superadmin Hibernate no filtra. */
    Optional<HorarioGeneral> findByGimnasioId(UUID gimnasioId);
}
