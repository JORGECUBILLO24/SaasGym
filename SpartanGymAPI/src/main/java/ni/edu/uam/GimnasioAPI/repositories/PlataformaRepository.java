package ni.edu.uam.GimnasioAPI.repositories;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.AdministradorGimnasioResponse;
import ni.edu.uam.GimnasioAPI.dto.GimnasioPlataformaResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.SociosNuevosMes;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.SuscripcionResumen;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.util.Descuento;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Modalidad;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Lo único de la API que mira varios gimnasios a la vez. Va en SQL directo porque Hibernate filtra
 * todo por el gimnasio de la sesión; por eso cada consulta nombra aquí su gimnasio.
 */
@Repository
@RequiredArgsConstructor
public class PlataformaRepository {

    private static final String LISTA = """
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
                   ) AS ultima_actividad,
                   COALESCE(c.modalidad, 'SIN_COBRO') AS modalidad, c.vence_el, c.vigencia_cambiada_en,
                   COALESCE(c.moneda_cobro, 'NIO') AS moneda_cobro,
                   COALESCE(c.precio_base, 0) + COALESCE((SELECT SUM(e.monto) FROM suscripcion_extras e
                                                          WHERE e.gimnasio_id = g.id), 0) AS subtotal,
                   c.descuento_nombre, c.descuento_tipo, c.descuento_valor, c.descuento_hasta,
                   p.nombre AS plan, p.id AS plan_id, g.numero
              FROM gimnasios g
              LEFT JOIN suscripciones c ON c.gimnasio_id = g.id
              LEFT JOIN planes_plataforma p ON p.id = c.plan_id
             WHERE NOT g.es_plataforma
            """;

    /** Los activos de todos los gimnasios. Quien la usa le agrega de cuál y el orden. */
    private static final String ADMINISTRADORES = """
            SELECT u.id, u.gimnasio_id, u.email,
                   COALESCE(NULLIF(TRIM(CONCAT(p.nombres, ' ', p.apellidos)), ''), u.email) AS nombre
              FROM usuarios u
              JOIN roles r ON r.id = u.rol_id
              LEFT JOIN personal p ON p.usuario_id = u.id
             WHERE u.activo AND r.nombre = 'ROLE_ADMIN'
            """;

    private final JdbcTemplate jdbcTemplate;

    /** Los socios con acceso siguen la misma regla que MembresiaSocioRepository.contarSociosConAcceso. */
    public List<GimnasioPlataformaResponse> listar(LocalDate hoy) {
        Map<UUID, List<AdministradorGimnasioResponse>> administradores = new HashMap<>();
        jdbcTemplate.query(ADMINISTRADORES + " ORDER BY nombre, u.email", (RowCallbackHandler) fila -> administradores
                .computeIfAbsent(fila.getObject("gimnasio_id", UUID.class), id -> new ArrayList<>()).add(administrador(fila, 0)));
        return jdbcTemplate.query(LISTA + " ORDER BY LOWER(g.nombre_comercial)", (fila, numero) -> gimnasio(fila, hoy,
                administradores.getOrDefault(fila.getObject("id", UUID.class), List.of())), hoy);
    }

    /** Vacío si no existe o si es la plataforma. */
    public Optional<GimnasioPlataformaResponse> buscar(UUID gimnasioId, LocalDate hoy) {
        return jdbcTemplate.query(LISTA + " AND g.id = ?", (fila, numero) -> gimnasio(fila, hoy, administradoresActivos(gimnasioId)), hoy, gimnasioId)
                .stream().findFirst();
    }

    private static GimnasioPlataformaResponse gimnasio(ResultSet fila, LocalDate hoy,
                                                       List<AdministradorGimnasioResponse> administradores) throws SQLException {
        return new GimnasioPlataformaResponse(
                fila.getObject("id", UUID.class),
                fila.getString("nombre_comercial"),
                fila.getString("slug"),
                fila.getString("moneda"),
                fila.getBoolean("activo"),
                instante(fila, "fecha_alta"),
                fila.getLong("sucursales"),
                fila.getLong("socios"),
                fila.getLong("con_acceso"),
                instante(fila, "ultima_actividad"),
                !fila.getBoolean("activo"),
                suscripcion(fila, hoy),
                fila.getString("plan"),
                fila.getObject("plan_id", UUID.class),
                fila.getInt("numero"),
                administradores);
    }

    private static SuscripcionResumen suscripcion(ResultSet fila, LocalDate hoy) throws SQLException {
        Modalidad modalidad = Modalidad.valueOf(fila.getString("modalidad"));
        LocalDate venceEl = fila.getObject("vence_el", LocalDate.class);
        OffsetDateTime cambiadaEn = fila.getObject("vigencia_cambiada_en", OffsetDateTime.class);
        LocalDate suspendidoDesde = ReglaSuscripcion.suspendido(venceEl, hoy)
                ? ReglaSuscripcion.suspendidoDesde(venceEl, cambiadaEn.toInstant(), FechaNegocio.zona()) : null;
        return new SuscripcionResumen(
                ReglaSuscripcion.estado(modalidad, venceEl, hoy),
                modalidad == Modalidad.PRUEBA,
                venceEl,
                venceEl == null ? null : ReglaSuscripcion.diasRestantes(venceEl, hoy),
                Descuento.aplicar(fila.getBigDecimal("subtotal"), SuscripcionRepository.descuento(fila), hoy),
                fila.getString("moneda_cobro"),
                ReglaSuscripcion.porDarDeBaja(suspendidoDesde, hoy));
    }

    /**
     * Cuántos socios se registraron en cada uno de los últimos 12 meses, con este. El mes es el del
     * gimnasio, no el del servidor: el alta del día 31 a las 20:00 no se va al mes siguiente.
     */
    public List<SociosNuevosMes> sociosNuevosPorMes(UUID gimnasioId, LocalDate hoy) {
        YearMonth primero = YearMonth.from(hoy).minusMonths(11);
        Map<String, Long> porMes = new HashMap<>();
        jdbcTemplate.query("""
                SELECT TO_CHAR(u.fecha_creacion AT TIME ZONE ? AT TIME ZONE ?, 'YYYY-MM') AS mes, COUNT(*) AS cantidad
                  FROM socios s
                  JOIN usuarios u ON u.id = s.usuario_id AND u.gimnasio_id = s.gimnasio_id
                 WHERE s.gimnasio_id = ? AND u.fecha_creacion IS NOT NULL
                 GROUP BY 1
                """, (RowCallbackHandler) fila -> porMes.put(fila.getString("mes"), fila.getLong("cantidad")),
                FechaNegocio.zonaDelServidor(), FechaNegocio.zona().getId(), gimnasioId);
        return IntStream.range(0, 12)
                .mapToObj(i -> primero.plusMonths(i).toString())
                .map(mes -> new SociosNuevosMes(mes, porMes.getOrDefault(mes, 0L)))
                .toList();
    }

    /** Sube auth_version: ninguna sesión ni enlace emitido hasta ahora vuelve a servir. */
    public void cerrarSesiones(UUID gimnasioId) {
        jdbcTemplate.update("UPDATE usuarios SET auth_version = auth_version + 1 WHERE gimnasio_id = ?", gimnasioId);
    }

    /** Quien no tiene ficha de personal sale con su correo como nombre. */
    public List<AdministradorGimnasioResponse> administradoresActivos(UUID gimnasioId) {
        return jdbcTemplate.query(ADMINISTRADORES + " AND u.gimnasio_id = ? ORDER BY nombre, u.email",
                PlataformaRepository::administrador, gimnasioId);
    }

    private static AdministradorGimnasioResponse administrador(ResultSet fila, int numero) throws SQLException {
        return new AdministradorGimnasioResponse(fila.getObject("id", UUID.class), fila.getString("nombre"), fila.getString("email"));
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
