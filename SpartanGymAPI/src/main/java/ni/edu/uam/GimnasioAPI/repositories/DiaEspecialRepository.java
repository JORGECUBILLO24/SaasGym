package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.DiaEspecial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Todas nombran su gimnasio, además del filtro de Hibernate. */
public interface DiaEspecialRepository extends JpaRepository<DiaEspecial, UUID> {

    List<DiaEspecial> findByGimnasioIdAndFechaBetweenOrderByFechaAsc(UUID gimnasioId, LocalDate desde, LocalDate hasta);

    Optional<DiaEspecial> findByGimnasioIdAndFecha(UUID gimnasioId, LocalDate fecha);

    List<DiaEspecial> findByGimnasioIdAndCerradoTrue(UUID gimnasioId);
}
