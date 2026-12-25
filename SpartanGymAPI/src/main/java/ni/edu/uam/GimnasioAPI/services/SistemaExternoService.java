package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.sql.Date;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Los datos para otros sistemas. Los nombres de los campos son parte del trato con quien los lee: se
 * agregan, no se cambian. Sin contraseñas, fotos, cédulas ni medidas.
 */
@Service
@RequiredArgsConstructor
public class SistemaExternoService {

    static final int POR_PAGINA = 100;
    private static final int DIAS = 366;

    private final JdbcTemplate jdbc;

    public record Pagina(List<Map<String, Object>> datos, int pagina, boolean hayMas) {
    }

    @Transactional(readOnly = true)
    public Pagina socios(int pagina) {
        return leer("""
                SELECT s.usuario_id AS "id", s.nombres AS "nombres", s.apellidos AS "apellidos", u.email AS "correo", s.telefono AS "telefono",
                       u.activo AS "cuentaActiva", c.nombre AS "sucursal", t.nombre AS "plan", m.fecha_vencimiento AS "vence",
                       COALESCE(u.activo AND LOWER(s.estado_acceso) <> 'suspendido' AND m.fecha_vencimiento >= ?
                                AND NOT COALESCE(? BETWEEN s.congelado_desde AND s.congelado_hasta, FALSE), FALSE) AS "puedeEntrar"
                  FROM socios s JOIN usuarios u ON u.id = s.usuario_id
                  LEFT JOIN sucursales c ON c.id = s.sucursal_id
                  LEFT JOIN membresias_socio m ON m.socio_id = s.usuario_id AND m.estado = 'Activa'
                  LEFT JOIN tipos_membresia t ON t.id = m.tipo_membresia_id
                 WHERE s.gimnasio_id = ? ORDER BY s.usuario_id""", pagina, FechaNegocio.hoy(), FechaNegocio.hoy(), gimnasio());
    }

    @Transactional(readOnly = true)
    public Pagina cobros(LocalDate desde, LocalDate hasta, int pagina) {
        exigirTramo(desde, hasta);
        return leer("""
                SELECT * FROM (
                  SELECT p.id AS "id", 'membresia' AS "tipo", p.numero_factura AS "factura", p.socio_id AS "socioId", p.monto AS "total",
                         p.metodo_pago AS "metodo", c.nombre AS "sucursal", p.fecha_transaccion AS "fecha", p.estado = 'Anulado' AS "anulado"
                    FROM pagos p LEFT JOIN sucursales c ON c.id = p.sucursal_id
                   WHERE p.gimnasio_id = ? AND p.estado IN ('Confirmado', 'Anulado') AND p.fecha_transaccion >= ? AND p.fecha_transaccion < ?
                  UNION ALL
                  SELECT v.id, 'venta', v.numero_factura, v.socio_id, v.total, v.metodo_pago, c.nombre, v.fecha_creacion, v.estado = 'Anulada'
                    FROM ventas_productos v LEFT JOIN sucursales c ON c.id = v.sucursal_id
                   WHERE v.gimnasio_id = ? AND v.estado IN ('Completada', 'Anulada') AND v.fecha_creacion >= ? AND v.fecha_creacion < ?) x
                 ORDER BY "fecha", "id\"""", pagina, gimnasio(), inicio(desde), inicio(hasta.plusDays(1)),
                gimnasio(), inicio(desde), inicio(hasta.plusDays(1)));
    }

    @Transactional(readOnly = true)
    public Pagina entradas(LocalDate desde, LocalDate hasta, int pagina) {
        exigirTramo(desde, hasta);
        return leer("""
                SELECT a.id AS "id", a.socio_id AS "socioId", a.fecha_hora AS "fecha", COALESCE(a.estado_acceso, 'Permitido') = 'Permitido' AS "permitida"
                  FROM asistencias a WHERE a.gimnasio_id = ? AND a.fecha_hora >= ? AND a.fecha_hora < ?
                 ORDER BY a.fecha_hora, a.id""", pagina, gimnasio(), inicio(desde), inicio(hasta.plusDays(1)));
    }

    private Pagina leer(String sql, int pagina, Object... datos) {
        if (pagina < 1 || pagina > 100_000) {
            throw new ReglaNegocioException("La página empieza en 1.");
        }
        List<Object> todos = new ArrayList<>(List.of(datos));
        todos.add(POR_PAGINA + 1);
        todos.add((pagina - 1) * (long) POR_PAGINA);
        List<Map<String, Object>> filas = jdbc.queryForList(sql + " LIMIT ? OFFSET ?", todos.toArray());
        boolean hayMas = filas.size() > POR_PAGINA;
        List<Map<String, Object>> estas = hayMas ? filas.subList(0, POR_PAGINA) : filas;
        estas.forEach(fila -> fila.replaceAll((campo, valor) -> {
            if (valor instanceof Timestamp momento) {
                return FechaNegocio.enElGimnasio(momento.toLocalDateTime());
            }
            return valor instanceof Date dia ? dia.toLocalDate() : valor;
        }));
        return new Pagina(estas, pagina, hayMas);
    }

    private static void exigirTramo(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde) || ChronoUnit.DAYS.between(desde, hasta) > DIAS) {
            throw new ReglaNegocioException("Pide un tramo de hasta un año, con «desde» antes que «hasta».");
        }
    }

    private static Object inicio(LocalDate dia) {
        return FechaNegocio.inicioEnServidor(dia);
    }

    private static UUID gimnasio() {
        return TenantContext.requireTenantId();
    }
}
