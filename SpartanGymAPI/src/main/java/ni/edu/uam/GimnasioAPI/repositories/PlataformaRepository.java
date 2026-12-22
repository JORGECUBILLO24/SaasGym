package ni.edu.uam.GimnasioAPI.repositories;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.AdministradorGimnasioResponse;
import ni.edu.uam.GimnasioAPI.dto.GimnasioPlataformaResponse;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Lo único de la API que mira varios gimnasios a la vez. Va en SQL directo porque Hibernate filtra
 * todo por el gimnasio de la sesión; por eso cada consulta nombra aquí su gimnasio.
 */
@Repository
@RequiredArgsConstructor
public class PlataformaRepository {

    private final JdbcTemplate jdbcTemplate;

    /** Los socios con acceso siguen la misma regla que MembresiaSocioRepository.contarSociosConAcceso. */
    public List<GimnasioPlataformaResponse> listar(LocalDate hoy) {
        return jdbcTemplate.query("""
                SELECT g.id, g.nombre_comercial, g.slug, g.moneda, g.activo, g.fecha_alta,
                       (SELECT COUNT(*) FROM sucursales s WHERE s.gimnasio_id = g.id) AS sucursales,
                       (SELECT COUNT(*) FROM socios s WHERE s.gimnasio_id = g.id) AS socios,
                       (SELECT COUNT(*)
                          FROM membresias_socio m
                          JOIN socios s ON s.usuario_id = m.socio_id
                          JOIN usuarios u ON u.id = s.usuario_id
                         WHERE m.gimnasio_id = g.id
                           AND m.estado = 'Activa'
                           AND m.fecha_vencimiento >= ?
                           AND u.activo
                           AND LOWER(COALESCE(s.estado_acceso, '')) <> 'suspendido') AS con_acceso,
                       GREATEST(
                           (SELECT MAX(p.fecha_transaccion) FROM pagos p
                             WHERE p.gimnasio_id = g.id AND p.estado = 'Confirmado'),
                           (SELECT MAX(a.fecha_hora) FROM asistencias a WHERE a.gimnasio_id = g.id)
                       ) AS ultima_actividad
                  FROM gimnasios g
                 WHERE NOT g.es_plataforma
                 ORDER BY LOWER(g.nombre_comercial)
                """,
                (fila, numero) -> new GimnasioPlataformaResponse(
                        fila.getObject("id", UUID.class),
                        fila.getString("nombre_comercial"),
                        fila.getString("slug"),
                        fila.getString("moneda"),
                        fila.getBoolean("activo"),
                        instante(fila, "fecha_alta"),
                        fila.getLong("sucursales"),
                        fila.getLong("socios"),
                        fila.getLong("con_acceso"),
                        instante(fila, "ultima_actividad")),
                hoy);
    }

    /** Sube auth_version: ninguna sesión ni enlace emitido hasta ahora vuelve a servir. */
    public void cerrarSesiones(UUID gimnasioId) {
        jdbcTemplate.update("UPDATE usuarios SET auth_version = auth_version + 1 WHERE gimnasio_id = ?", gimnasioId);
    }

    /** Quien no tiene ficha de personal sale con su correo como nombre. */
    public List<AdministradorGimnasioResponse> administradoresActivos(UUID gimnasioId) {
        return jdbcTemplate.query("""
                SELECT u.id, u.email,
                       COALESCE(NULLIF(TRIM(CONCAT(p.nombres, ' ', p.apellidos)), ''), u.email) AS nombre
                  FROM usuarios u
                  JOIN roles r ON r.id = u.rol_id
                  LEFT JOIN personal p ON p.usuario_id = u.id
                 WHERE u.gimnasio_id = ? AND u.activo AND r.nombre = 'ROLE_ADMIN'
                 ORDER BY nombre, u.email
                """,
                (fila, numero) -> new AdministradorGimnasioResponse(
                        fila.getObject("id", UUID.class), fila.getString("nombre"), fila.getString("email")),
                gimnasioId);
    }

    /** Quién, para quién y cuándo. El enlace no se guarda ni se puede reconstruir desde aquí. */
    public void registrarEnlace(UUID gimnasioId, Usuario administrador, Usuario autor, Instant vence) {
        jdbcTemplate.update("""
                INSERT INTO enlaces_acceso_generados
                    (gimnasio_id, administrador_id, administrador_correo, generado_por, generado_por_correo, vence_en)
                VALUES (?, ?, ?, ?, ?, ?)
                """, gimnasioId, administrador.getId(), administrador.getEmail(), autor.getId(), autor.getEmail(),
                vence.atOffset(ZoneOffset.UTC));
    }

    /** Las horas se guardan sin zona, en la del servidor. */
    private static Instant instante(ResultSet fila, String columna) throws SQLException {
        LocalDateTime hora = fila.getObject(columna, LocalDateTime.class);
        return hora == null ? null : hora.atZone(ZoneId.systemDefault()).toInstant();
    }
}
