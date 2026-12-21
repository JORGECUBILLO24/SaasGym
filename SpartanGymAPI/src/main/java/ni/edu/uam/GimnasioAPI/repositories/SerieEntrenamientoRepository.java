package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.SerieEntrenamiento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Lecturas del registro de entrenamiento. Las dos consultas nativas no pasan por el filtro de
 * @TenantId: llevan gimnasio_id y socio_id a mano en cada tabla con datos de un socio.
 */
public interface SerieEntrenamientoRepository extends JpaRepository<SerieEntrenamiento, UUID> {

    interface UltimaSesion {
        Long getEjercicioId();

        UUID getSesionId();

        LocalDate getFecha();
    }

    interface Record {
        Long getEjercicioId();

        UUID getSerieId();

        BigDecimal getPesoKg();

        Integer getRepeticiones();

        LocalDate getFecha();
    }

    /** La sesión más reciente con cada ejercicio que esté en alguna rutina del socio. */
    @Query(nativeQuery = true, value = """
            SELECT DISTINCT ON (x.ejercicio_id)
                   x.ejercicio_id AS "ejercicioId", s.id AS "sesionId", s.fecha AS "fecha"
            FROM series_entrenamiento x
            JOIN sesiones_entrenamiento s ON s.id = x.sesion_id
            WHERE x.gimnasio_id = :gimnasioId AND x.socio_id = :socioId AND NOT x.eliminada
              AND x.ejercicio_id IN (
                  SELECT d.ejercicio_id FROM detalle_rutinas d JOIN rutinas r ON r.id = d.rutina_id
                  WHERE r.gimnasio_id = :gimnasioId AND r.socio_id = :socioId)
            ORDER BY x.ejercicio_id, s.fecha DESC, s.iniciada_en DESC, s.id DESC
            """)
    List<UltimaSesion> ultimasSesiones(@Param("gimnasioId") UUID gimnasioId, @Param("socioId") UUID socioId);

    /**
     * La mejor serie de cada ejercicio, contando todas las rutinas: más peso, luego más
     * repeticiones y, si se repite, la primera vez. Se calcula al consultar: así, corregir o
     * borrar una serie nunca deja un récord falso.
     */
    @Query(nativeQuery = true, value = """
            SELECT DISTINCT ON (x.ejercicio_id)
                   x.ejercicio_id AS "ejercicioId", x.id AS "serieId", x.peso_kg AS "pesoKg",
                   x.repeticiones AS "repeticiones", s.fecha AS "fecha"
            FROM series_entrenamiento x
            JOIN sesiones_entrenamiento s ON s.id = x.sesion_id
            JOIN ejercicios e ON e.id = x.ejercicio_id AND NOT e.peso_es_asistencia
            WHERE x.gimnasio_id = :gimnasioId AND x.socio_id = :socioId AND NOT x.eliminada
            ORDER BY x.ejercicio_id, x.peso_kg DESC, x.repeticiones DESC, x.realizada_en, x.id
            """)
    List<Record> records(@Param("gimnasioId") UUID gimnasioId, @Param("socioId") UUID socioId);

    List<SerieEntrenamiento> findBySocioIdAndSesionIdInAndEjercicioIdInAndEliminadaFalseOrderByNumeroAscRealizadaEnAscIdAsc(
            UUID socioId, Collection<UUID> sesiones, Collection<Long> ejercicios);
}
