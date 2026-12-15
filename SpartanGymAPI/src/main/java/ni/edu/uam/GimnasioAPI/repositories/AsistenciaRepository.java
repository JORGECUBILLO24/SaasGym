package ni.edu.uam.GimnasioAPI.repositories;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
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

    // --- Reportes: se cuentan y suman en la base, no cargando tablas completas en memoria ---
    long countBySocio_Sucursal_Id(UUID sucursalId);

    /** [hora, cantidad] por hora del día, de la más concurrida a la menos. */
    @Query("select extract(hour from a.fechaHora), count(a) from Asistencia a "
            + "group by extract(hour from a.fechaHora) order by count(a) desc")
    List<Object[]> conteoPorHora();

    @Query("select extract(hour from a.fechaHora), count(a) from Asistencia a "
            + "where a.socio.sucursal.id = :sucursalId "
            + "group by extract(hour from a.fechaHora) order by count(a) desc")
    List<Object[]> conteoPorHora(@Param("sucursalId") UUID sucursalId);
}
