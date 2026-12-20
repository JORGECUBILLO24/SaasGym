package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.DiaEspecial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Todas filtran por gimnasio a mano: con el acceso raíz del superadmin Hibernate no filtra. */
public interface DiaEspecialRepository extends JpaRepository<DiaEspecial, UUID> {

    List<DiaEspecial> findByGimnasioIdAndFechaBetweenOrderByFechaAsc(UUID gimnasioId, LocalDate desde, LocalDate hasta);

    Optional<DiaEspecial> findByGimnasioIdAndFecha(UUID gimnasioId, LocalDate fecha);

    List<DiaEspecial> findByGimnasioIdAndCerradoTrue(UUID gimnasioId);
}
