package ni.edu.uam.GimnasioAPI.repositories;

import java.util.Collection;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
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

    /** IDs de las membresías que siguen Activas aunque su último día ya pasó. */
    @Query("select m.id from MembresiaSocio m where m.estado = 'Activa' and m.fechaVencimiento < :hoy")
    List<UUID> idsActivasVencidasAntesDe(@Param("hoy") LocalDate hoy);

    /**
     * Pasa a Vencida solo si todavía está Activa y vencida. Devuelve 1 si esta llamada la venció y
     * 0 si ya no aplicaba (otra réplica la procesó, o el socio renovó entre la consulta y ahora).
     * Así el aviso al socio sale una sola vez aunque el proceso corra varias veces.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update MembresiaSocio m set m.estado = 'Vencida' "
            + "where m.id = :id and m.estado = 'Activa' and m.fechaVencimiento < :hoy")
    int marcarVencida(@Param("id") UUID id, @Param("hoy") LocalDate hoy);

    // --- Reportes: se cuentan y suman en la base, no cargando tablas completas en memoria ---
    long countByEstadoAndSocio_Sucursal_Id(String estado, UUID sucursalId);

    /**
     * Socios que HOY pueden entrar con el QR: la misma regla de AsistenciaService.decidirAcceso
     * (membresía Activa que no venció, cuenta activa y acceso no suspendido). Un socio tiene a lo
     * sumo una membresía Activa (índice único), así que contar membresías es contar socios.
     */
    @Query("""
            select count(m) from MembresiaSocio m
            where m.estado = 'Activa'
              and (m.fechaVencimiento is null or m.fechaVencimiento >= :hoy)
              and m.socio.usuario.activo = true
              and lower(coalesce(m.socio.estadoAcceso, '')) <> 'suspendido'
            """)
    long contarSociosConAcceso(@Param("hoy") LocalDate hoy);

    @Query("""
            select count(m) from MembresiaSocio m
            where m.estado = 'Activa'
              and (m.fechaVencimiento is null or m.fechaVencimiento >= :hoy)
              and m.socio.usuario.activo = true
              and lower(coalesce(m.socio.estadoAcceso, '')) <> 'suspendido'
              and m.socio.sucursal.id = :sucursalId
            """)
    long contarSociosConAcceso(@Param("hoy") LocalDate hoy, @Param("sucursalId") UUID sucursalId);

    long countByEstadoIn(Collection<String> estados);

    long countByEstadoInAndSocio_Sucursal_Id(Collection<String> estados, UUID sucursalId);
}
