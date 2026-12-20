package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.DiaCierre;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface DiaCierreRepository extends JpaRepository<DiaCierre, UUID> {

    List<DiaCierre> findAllByOrderByFechaAsc();

    boolean existsByFecha(LocalDate fecha);
}
