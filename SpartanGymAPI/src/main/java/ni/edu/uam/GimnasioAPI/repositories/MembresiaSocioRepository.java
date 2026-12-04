package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MembresiaSocioRepository extends JpaRepository<MembresiaSocio, UUID> {

    // Usamos SocioUsuarioId porque es la llave real del Socio (usado en BFF y Pagos)
    Optional<MembresiaSocio> findBySocioUsuarioIdAndEstado(UUID socioId, String estado);

    // NUEVO: Para el Cron Job (Busca las membresías activas cuya fecha ya expiró)
    List<MembresiaSocio> findByEstadoAndFechaVencimientoBefore(String estado, LocalDate fecha);

    List<MembresiaSocio> findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc(String estado, LocalDate fecha);

    long countByEstado(String estado);

    boolean existsBySocioUsuarioId(UUID socioId);

    List<MembresiaSocio> findAllByOrderByFechaVencimientoAsc();

    List<MembresiaSocio> findBySocioUsuarioIdOrderByFechaInicioDesc(UUID socioId);

    Optional<MembresiaSocio> findByPagoId(UUID pagoId);

    Optional<MembresiaSocio> findFirstBySocioUsuarioIdAndEstado(UUID socioId, String estado);

    Optional<MembresiaSocio> findFirstBySocioUsuarioIdAndEstadoAndFechaInicioLessThanEqual(
            UUID socioId, String estado, LocalDate fecha);

    List<MembresiaSocio> findByEstadoAndFechaVencimientoBetweenOrderByFechaVencimientoAsc(String estado, LocalDate inicio, LocalDate fin);
}