package ni.edu.uam.GimnasioAPI.repositories;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AsistenciaRepository extends JpaRepository<Asistencia, UUID> {
    List<Asistencia> findBySocioUsuarioIdOrderByFechaHoraDesc(UUID socioId);

    /** HU-07: las últimas visitas que muestra la ficha del socio. */
    /** Los días en que su membresía estuvo congelada: no cuentan como falta. */
    @Query(nativeQuery = true, value = "SELECT DISTINCT CAST(d AS date) FROM congelaciones c, "
            + "generate_series(c.desde, c.hasta, interval '1 day') d WHERE c.socio_id = :socioId")
    List<LocalDate> diasCongelados(@Param("socioId") UUID socioId);

    List<Asistencia> findTop50ByOrderByFechaHoraDesc();

    List<Asistencia> findTop50BySocio_Sucursal_IdOrderByFechaHoraDesc(UUID sucursalId);

    List<Asistencia> findTop10BySocioUsuarioIdOrderByFechaHoraDesc(UUID socioId);

    boolean existsByQrTokenHash(String qrTokenHash);

    Optional<Asistencia> findByQrTokenHash(String qrTokenHash);

    /** La primera entrada de ese rango con la misma decisión: la de hoy, si ya entró. */
    Optional<Asistencia> findFirstBySocioUsuarioIdAndEstadoAccesoAndFechaHoraGreaterThanEqualAndFechaHoraLessThanOrderByFechaHoraAsc(
            UUID socioId, String estadoAcceso, LocalDateTime desde, LocalDateTime hasta);

    /** Dos escaneos del mismo socio a la vez van uno detrás del otro: el segundo ya ve la entrada del primero. */
    @Query(nativeQuery = true, value = "SELECT usuario_id FROM socios WHERE usuario_id = :socioId FOR NO KEY UPDATE")
    Optional<UUID> bloquearSocio(@Param("socioId") UUID socioId);

    @Modifying
    @Query(nativeQuery = true, value = """
            INSERT INTO asistencia_reingresos (qr_token_hash, gimnasio_id, asistencia_id, ocurrido_en)
            VALUES (:hash, :gimnasioId, :asistenciaId, :ocurridoEn)
            """)
    void anotarReingreso(@Param("hash") String hash, @Param("gimnasioId") UUID gimnasioId,
                         @Param("asistenciaId") UUID asistenciaId, @Param("ocurridoEn") Instant ocurridoEn);

    /** Los hash no se repiten entre gimnasios. */
    @Query(nativeQuery = true, value = "SELECT EXISTS (SELECT 1 FROM asistencia_reingresos WHERE qr_token_hash = :hash)")
    boolean existeReingreso(@Param("hash") String hash);

    /** La entrada del día a la que corresponde un código usado para volver a pasar. */
    @Query(nativeQuery = true, value = """
            SELECT a.* FROM asistencias a JOIN asistencia_reingresos r ON r.asistencia_id = a.id
             WHERE r.qr_token_hash = :hash AND r.gimnasio_id = :gimnasioId
            """)
    Optional<Asistencia> buscarPorReingreso(@Param("hash") String hash, @Param("gimnasioId") UUID gimnasioId);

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
