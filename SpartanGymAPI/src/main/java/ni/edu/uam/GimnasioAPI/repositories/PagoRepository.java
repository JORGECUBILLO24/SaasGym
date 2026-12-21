package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.Pago;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PagoRepository extends JpaRepository<Pago, UUID> {

    @Query("select coalesce(sum(p.monto), 0) from Pago p where p.estado = 'Confirmado'")
    BigDecimal sumMontoTotal();

    List<Pago> findAllByOrderByFechaTransaccionDesc();

    List<Pago> findBySocioUsuarioIdOrderByFechaTransaccionDesc(UUID socioId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Pago p where p.id = :idPago")
    Optional<Pago> findByIdForUpdate(@Param("idPago") UUID idPago);

    // --- Reportes: se cuentan y suman en la base, no cargando tablas completas en memoria ---
    long countByEstado(String estado);

    long countByEstadoAndSocio_Sucursal_Id(String estado, UUID sucursalId);

    @Query("select coalesce(sum(p.monto), 0) from Pago p where p.estado = 'Confirmado' and p.socio.sucursal.id = :sucursalId")
    BigDecimal sumMontoConfirmadoPorSucursal(@Param("sucursalId") UUID sucursalId);

    /** Pagos confirmados con fecha en [desde, hasta), en la hora con que los guarda el servidor. */
    @Query("select coalesce(sum(p.monto), 0) from Pago p where p.estado = 'Confirmado' "
            + "and p.fechaTransaccion >= :desde and p.fechaTransaccion < :hasta")
    BigDecimal sumMontoConfirmadoEntre(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    @Query("select coalesce(sum(p.monto), 0) from Pago p where p.estado = 'Confirmado' "
            + "and p.fechaTransaccion >= :desde and p.fechaTransaccion < :hasta and p.socio.sucursal.id = :sucursalId")
    BigDecimal sumMontoConfirmadoEntre(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta,
                                       @Param("sucursalId") UUID sucursalId);
}
