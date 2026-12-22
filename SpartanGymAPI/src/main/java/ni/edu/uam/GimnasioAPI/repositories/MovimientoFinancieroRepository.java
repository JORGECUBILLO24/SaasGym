package ni.edu.uam.GimnasioAPI.repositories;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import ni.edu.uam.GimnasioAPI.models.MovimientoFinanciero;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface MovimientoFinancieroRepository extends JpaRepository<MovimientoFinanciero, UUID> {

    // --- Reportes: se cuentan y suman en la base, no cargando tablas completas en memoria ---
    long countByTipoIgnoreCase(String tipo);

    long countByTipoIgnoreCaseAndSucursal_Id(String tipo, UUID sucursalId);

    @Query("select coalesce(sum(m.monto), 0) from MovimientoFinanciero m where lower(m.tipo) = lower(:tipo)")
    BigDecimal sumMontoPorTipo(@Param("tipo") String tipo);

    @Query("select coalesce(sum(m.monto), 0) from MovimientoFinanciero m where lower(m.tipo) = lower(:tipo) and m.sucursal.id = :sucursalId")
    BigDecimal sumMontoPorTipo(@Param("tipo") String tipo, @Param("sucursalId") UUID sucursalId);

    /** Movimientos de un tipo con fecha en [desde, hasta), en la hora con que los guarda el servidor. */
    @Query("select coalesce(sum(m.monto), 0) from MovimientoFinanciero m where lower(m.tipo) = lower(:tipo) "
            + "and m.fechaTransaccion >= :desde and m.fechaTransaccion < :hasta")
    BigDecimal sumMontoPorTipoEntre(@Param("tipo") String tipo, @Param("desde") LocalDateTime desde,
                                    @Param("hasta") LocalDateTime hasta);

    @Query("select coalesce(sum(m.monto), 0) from MovimientoFinanciero m where lower(m.tipo) = lower(:tipo) "
            + "and m.fechaTransaccion >= :desde and m.fechaTransaccion < :hasta and m.sucursal.id = :sucursalId")
    BigDecimal sumMontoPorTipoEntre(@Param("tipo") String tipo, @Param("desde") LocalDateTime desde,
                                    @Param("hasta") LocalDateTime hasta, @Param("sucursalId") UUID sucursalId);

    List<MovimientoFinanciero> findBySucursal_Id(UUID sucursalId);

    List<MovimientoFinanciero> findTop12ByOrderByFechaTransaccionDesc();

    List<MovimientoFinanciero> findTop12BySucursal_IdOrderByFechaTransaccionDesc(UUID sucursalId);
}
