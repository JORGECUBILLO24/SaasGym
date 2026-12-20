package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.ComidaRegistrada;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ComidaRegistradaRepository extends JpaRepository<ComidaRegistrada, UUID> {

    @EntityGraph(attributePaths = "ingredientes")
    List<ComidaRegistrada> findBySocioIdAndFechaOrderByCreadoEnAsc(UUID socioId, LocalDate fecha);

    Optional<ComidaRegistrada> findByIdAndSocioId(UUID id, UUID socioId);

    /** Sin ingredientes: para el calendario solo hacen falta fecha y calorías. */
    List<ComidaRegistrada> findBySocioIdAndFechaBetween(UUID socioId, LocalDate desde, LocalDate hasta);
}
