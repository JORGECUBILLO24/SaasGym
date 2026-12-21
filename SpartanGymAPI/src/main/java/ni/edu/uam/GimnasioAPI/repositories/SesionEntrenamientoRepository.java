package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.SesionEntrenamiento;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface SesionEntrenamientoRepository extends JpaRepository<SesionEntrenamiento, UUID> {

    /** Sesiones del socio con alguna serie no borrada de ese ejercicio, de la más nueva a la más vieja. */
    @Query("""
            SELECT s FROM SesionEntrenamiento s
            WHERE s.socioId = :socioId AND s.fecha < :antesDe
              AND EXISTS (SELECT 1 FROM SerieEntrenamiento x
                          WHERE x.sesionId = s.id AND x.socioId = :socioId
                            AND x.ejercicioId = :ejercicioId AND x.eliminada = FALSE)
            ORDER BY s.fecha DESC, s.iniciadaEn DESC, s.id DESC
            """)
    List<SesionEntrenamiento> conEjercicio(@Param("socioId") UUID socioId, @Param("ejercicioId") Long ejercicioId,
                                           @Param("antesDe") LocalDate antesDe, Limit limite);
}
