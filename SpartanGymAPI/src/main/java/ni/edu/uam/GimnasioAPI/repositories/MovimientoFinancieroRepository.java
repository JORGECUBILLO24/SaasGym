package ni.edu.uam.GimnasioAPI.repositories;

import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import ni.edu.uam.GimnasioAPI.models.MovimientoFinanciero;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface MovimientoFinancieroRepository extends JpaRepository<MovimientoFinanciero, UUID> {

    // --- Reportes: se cuentan y suman en la base, no cargando tablas completas en memoria ---
    long countByTipoIgnoreCaseAndAnuladoEnIsNull(String tipo);

    long countByTipoIgnoreCaseAndSucursal_IdAndAnuladoEnIsNull(String tipo, UUID sucursalId);

    @Query("select coalesce(sum(m.monto), 0) from MovimientoFinanciero m where m.anuladoEn is null and lower(m.tipo) = lower(:tipo)")
    BigDecimal sumMontoPorTipo(@Param("tipo") String tipo);

    @Query("select coalesce(sum(m.monto), 0) from MovimientoFinanciero m where m.anuladoEn is null and lower(m.tipo) = lower(:tipo) and m.sucursal.id = :sucursalId")
    BigDecimal sumMontoPorTipo(@Param("tipo") String tipo, @Param("sucursalId") UUID sucursalId);

    /** Movimientos de un tipo con fecha en [desde, hasta), en la hora con que los guarda el servidor. */
    @Query("select coalesce(sum(m.monto), 0) from MovimientoFinanciero m where m.anuladoEn is null and lower(m.tipo) = lower(:tipo) "
            + "and m.fechaTransaccion >= :desde and m.fechaTransaccion < :hasta")
    BigDecimal sumMontoPorTipoEntre(@Param("tipo") String tipo, @Param("desde") LocalDateTime desde,
                                    @Param("hasta") LocalDateTime hasta);

    @Query("select coalesce(sum(m.monto), 0) from MovimientoFinanciero m where m.anuladoEn is null and lower(m.tipo) = lower(:tipo) "
            + "and m.fechaTransaccion >= :desde and m.fechaTransaccion < :hasta and m.sucursal.id = :sucursalId")
    BigDecimal sumMontoPorTipoEntre(@Param("tipo") String tipo, @Param("desde") LocalDateTime desde,
                                    @Param("hasta") LocalDateTime hasta, @Param("sucursalId") UUID sucursalId);

    List<MovimientoFinanciero> findBySucursal_IdAndAnuladoEnIsNull(UUID sucursalId);

    List<MovimientoFinanciero> findTop12ByAnuladoEnIsNullOrderByFechaTransaccionDesc();

    List<MovimientoFinanciero> findTop12BySucursal_IdAndAnuladoEnIsNullOrderByFechaTransaccionDesc(UUID sucursalId);

    List<MovimientoFinanciero> findByAnuladoEnIsNull();

    Optional<MovimientoFinanciero> findByVentaId(UUID ventaId);

    /** Bloqueado: dos personas anulando a la vez no lo anulan dos veces. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MovimientoFinanciero m where m.id = :id")
    Optional<MovimientoFinanciero> findByIdForUpdate(@Param("id") UUID id);

    long countBySucursalIsNullAndAnuladoEnIsNull();

    /** Mensualidades anotadas a mano: las que también se cobraron en Renovaciones cuentan dos veces. */
    @Query("select m from MovimientoFinanciero m where m.anuladoEn is null and m.ventaId is null "
            + "and lower(m.tipo) = 'ingreso' and lower(m.categoria) in ('membresía', 'membresia') order by m.fechaTransaccion desc")
    List<MovimientoFinanciero> membresiasAMano();
}
