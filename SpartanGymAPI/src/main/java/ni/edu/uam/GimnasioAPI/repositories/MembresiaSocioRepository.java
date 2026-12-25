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
import java.util.Set;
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

    List<MembresiaSocio> findBySocio_Sucursal_IdOrderByFechaVencimientoAsc(UUID sucursalId);

    List<MembresiaSocio> findByEstado(String estado);

    /** Los socios que alguna vez tuvieron membresía. */
    @Query("select distinct m.socio.usuarioId from MembresiaSocio m")
    Set<UUID> sociosQueTuvieron();

    List<MembresiaSocio> findBySocioUsuarioIdOrderByFechaInicioDesc(UUID socioId);

    Optional<MembresiaSocio> findByPagoId(UUID pagoId);

    /** Si otra se cobró encima de esta. */
    boolean existsByAnteriorIdAndEstadoNot(UUID anteriorId, String estado);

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
     * (membresía Activa que no venció, cuenta activa, sin congelar y acceso no suspendido). Un socio tiene a lo
     * sumo una membresía Activa (índice único), así que contar membresías es contar socios.
     */
    @Query("""
            select count(m) from MembresiaSocio m
            where m.estado = 'Activa'
              and (m.fechaVencimiento is null or m.fechaVencimiento >= :hoy)
              and m.socio.usuario.activo = true
              and lower(coalesce(m.socio.estadoAcceso, '')) <> 'suspendido'
              and (m.socio.congeladoDesde is null or :hoy not between m.socio.congeladoDesde and m.socio.congeladoHasta)
            """)
    long contarSociosConAcceso(@Param("hoy") LocalDate hoy);

    @Query("""
            select count(m) from MembresiaSocio m
            where m.estado = 'Activa'
              and (m.fechaVencimiento is null or m.fechaVencimiento >= :hoy)
              and m.socio.usuario.activo = true
              and lower(coalesce(m.socio.estadoAcceso, '')) <> 'suspendido'
              and (m.socio.congeladoDesde is null or :hoy not between m.socio.congeladoDesde and m.socio.congeladoHasta)
              and m.socio.sucursal.id = :sucursalId
            """)
    long contarSociosConAcceso(@Param("hoy") LocalDate hoy, @Param("sucursalId") UUID sucursalId);

    /**
     * Socios (distintos) con alguna membresía cuyo último día cayó entre desde y hasta, ambos
     * incluidos. Activa cuenta porque el proceso nocturno puede no haberla pasado aún a Vencida;
     * Renovada es la que se renovó antes de vencer (conserva su fecha original). Pendiente y
     * Cancelada no cuentan: nunca estuvieron vigentes o se anularon.
     */
    @Query("""
            select count(distinct m.socio.usuarioId) from MembresiaSocio m
            where m.estado in ('Activa', 'Vencida', 'Renovada')
              and m.fechaVencimiento between :desde and :hasta
            """)
    long contarSociosConVencimientoEntre(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta);

    @Query("""
            select count(distinct m.socio.usuarioId) from MembresiaSocio m
            where m.estado in ('Activa', 'Vencida', 'Renovada')
              and m.fechaVencimiento between :desde and :hasta
              and m.socio.sucursal.id = :sucursalId
            """)
    long contarSociosConVencimientoEntre(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                         @Param("sucursalId") UUID sucursalId);

    /**
     * De los socios del conteo anterior, los que hoy ya tienen otra membresía Activa o Programada
     * que vence hoy o después (o no vence). hasta debe ser anterior a hoy: así esa membresía nueva
     * nunca es la misma que venció.
     */
    @Query("""
            select count(distinct m.socio.usuarioId) from MembresiaSocio m
            where m.estado in ('Activa', 'Vencida', 'Renovada')
              and m.fechaVencimiento between :desde and :hasta
              and exists (select n.id from MembresiaSocio n
                          where n.socio = m.socio
                            and n.estado in ('Activa', 'Programada')
                            and (n.fechaVencimiento is null or n.fechaVencimiento >= :hoy))
            """)
    long contarSociosQueRenovaron(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                  @Param("hoy") LocalDate hoy);

    @Query("""
            select count(distinct m.socio.usuarioId) from MembresiaSocio m
            where m.estado in ('Activa', 'Vencida', 'Renovada')
              and m.fechaVencimiento between :desde and :hasta
              and m.socio.sucursal.id = :sucursalId
              and exists (select n.id from MembresiaSocio n
                          where n.socio = m.socio
                            and n.estado in ('Activa', 'Programada')
                            and (n.fechaVencimiento is null or n.fechaVencimiento >= :hoy))
            """)
    long contarSociosQueRenovaron(@Param("desde") LocalDate desde, @Param("hasta") LocalDate hasta,
                                  @Param("hoy") LocalDate hoy, @Param("sucursalId") UUID sucursalId);

    long countByEstadoIn(Collection<String> estados);

    long countByEstadoInAndSocio_Sucursal_Id(Collection<String> estados, UUID sucursalId);
}
