package ni.edu.uam.GimnasioAPI.repositories;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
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

    /**
     * [hora, cantidad] por hora del día en la zona del gimnasio, de la más concurrida a la menos.
     * La hora se guarda con el reloj del servidor (UTC en Render): sin convertirla, un ingreso a
     * las 19:00 de Managua caía en la franja de la 1:00.
     */
    default List<Object[]> conteoPorHora() {
        return conteoPorHoraLocal(TenantContext.gimnasioActual(), FechaNegocio.zonaDelServidor(),
                FechaNegocio.zona().getId());
    }

    default List<Object[]> conteoPorHora(UUID sucursalId) {
        return conteoPorHoraLocal(TenantContext.gimnasioActual(), sucursalId, FechaNegocio.zonaDelServidor(),
                FechaNegocio.zona().getId());
    }

    // Consulta nativa: Hibernate no filtra el gimnasio (@TenantId) en SQL propio, por eso va a mano.
    @Query(nativeQuery = true, value = """
            SELECT CAST(EXTRACT(HOUR FROM ((a.fecha_hora AT TIME ZONE :zonaServidor) AT TIME ZONE :zonaGimnasio)) AS INTEGER) AS hora,
                   COUNT(*) AS cantidad
            FROM asistencias a
            WHERE a.gimnasio_id = :gimnasioId
            GROUP BY hora
            ORDER BY cantidad DESC, hora
            """)
    List<Object[]> conteoPorHoraLocal(@Param("gimnasioId") UUID gimnasioId,
                                      @Param("zonaServidor") String zonaServidor,
                                      @Param("zonaGimnasio") String zonaGimnasio);

    @Query(nativeQuery = true, value = """
            SELECT CAST(EXTRACT(HOUR FROM ((a.fecha_hora AT TIME ZONE :zonaServidor) AT TIME ZONE :zonaGimnasio)) AS INTEGER) AS hora,
                   COUNT(*) AS cantidad
            FROM asistencias a
            JOIN socios s ON s.usuario_id = a.socio_id
            WHERE a.gimnasio_id = :gimnasioId AND s.sucursal_id = :sucursalId
            GROUP BY hora
            ORDER BY cantidad DESC, hora
            """)
    List<Object[]> conteoPorHoraLocal(@Param("gimnasioId") UUID gimnasioId,
                                      @Param("sucursalId") UUID sucursalId,
                                      @Param("zonaServidor") String zonaServidor,
                                      @Param("zonaGimnasio") String zonaGimnasio);
}
