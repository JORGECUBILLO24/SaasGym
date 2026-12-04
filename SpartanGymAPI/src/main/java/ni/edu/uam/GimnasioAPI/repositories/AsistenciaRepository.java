package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.Asistencia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AsistenciaRepository extends JpaRepository<Asistencia, UUID> {
    List<Asistencia> findBySocioUsuarioIdOrderByFechaHoraDesc(UUID socioId);

    /** HU-07: las últimas visitas que muestra la ficha del socio. */
    List<Asistencia> findTop10BySocioUsuarioIdOrderByFechaHoraDesc(UUID socioId);

    boolean existsByQrTokenHash(String qrTokenHash);

    Optional<Asistencia> findByQrTokenHash(String qrTokenHash);
}
