package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.NoAutenticadoException;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** A quién conviene escribirle hoy: por vencer, vencidos hace poco y quienes tienen membresía pero no vienen. */
@Service
@RequiredArgsConstructor
public class SeguimientoSociosService {

    static final int DIAS_POR_VENCER = 7;
    static final int DIAS_VENCIDOS = 30;
    static final int DIAS_SIN_VENIR = 14;

    private final JdbcTemplate jdbc;
    private final UsuarioRepository usuarioRepository;
    private final AlcanceSucursal alcanceSucursal;

    public record SocioPorContactar(UUID id, String nombre, String telefono, String correo, String sucursal, String plan,
                                    LocalDate vence, LocalDate ultimaEntrada) {
    }

    public record Seguimiento(List<SocioPorContactar> porVencer, List<SocioPorContactar> vencidos, List<SocioPorContactar> sinVenir) {
    }

    private record Fila(SocioPorContactar socio, boolean yaRenovo, LocalDate primeraMembresia, LocalDate congeladoHasta) {
        /** Desde cuándo no viene: su última entrada, o cuando se inscribió, o cuando terminó de estar congelado. */
        LocalDate faltaDesde() {
            LocalDate desde = socio.ultimaEntrada() != null ? socio.ultimaEntrada() : primeraMembresia;
            return congeladoHasta != null && congeladoHasta.isAfter(desde) ? congeladoHasta : desde;
        }
    }

    @Transactional(readOnly = true)
    public Seguimiento consultar(Authentication auth) {
        UUID sucursal = alcanceSucursal.sucursalRestringida(usuarioRepository.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new NoAutenticadoException("Usuario no encontrado"))).orElse(null);
        LocalDate hoy = FechaNegocio.hoy();
        List<Fila> filas = jdbc.query("""
                SELECT s.usuario_id, s.nombres || ' ' || s.apellidos AS nombre, s.telefono, u.email, su.nombre AS sucursal, t.nombre AS plan,
                       m.fecha_vencimiento, s.congelado_hasta, e.ultima,
                       (SELECT min(x.fecha_inicio) FROM membresias_socio x WHERE x.socio_id = s.usuario_id AND x.estado <> 'Cancelada') AS primera,
                       EXISTS (SELECT 1 FROM membresias_socio x WHERE x.socio_id = s.usuario_id AND x.estado = 'Programada') AS ya_renovo
                  FROM socios s
                  JOIN usuarios u ON u.id = s.usuario_id AND u.activo
                  JOIN LATERAL (SELECT x.fecha_vencimiento, x.tipo_membresia_id FROM membresias_socio x
                                 WHERE x.socio_id = s.usuario_id AND x.estado IN ('Activa', 'Vencida')
                                 ORDER BY x.fecha_vencimiento DESC LIMIT 1) m ON TRUE
                  JOIN tipos_membresia t ON t.id = m.tipo_membresia_id
                  LEFT JOIN sucursales su ON su.id = s.sucursal_id
                  LEFT JOIN LATERAL (SELECT max(a.fecha_hora) AS ultima FROM asistencias a
                                      WHERE a.socio_id = s.usuario_id AND coalesce(a.estado_acceso, 'Permitido') = 'Permitido') e ON TRUE
                 WHERE s.gimnasio_id = ? AND s.estado_acceso IS DISTINCT FROM 'Suspendido' AND m.fecha_vencimiento >= ?
                   AND (?::uuid IS NULL OR s.sucursal_id = ?)
                """, (fila, numero) -> {
            Timestamp ultima = fila.getTimestamp("ultima");
            return new Fila(new SocioPorContactar(fila.getObject("usuario_id", UUID.class), fila.getString("nombre"), fila.getString("telefono"),
                    fila.getString("email"), fila.getString("sucursal"), fila.getString("plan"), fila.getObject("fecha_vencimiento", LocalDate.class),
                    ultima == null ? null : FechaNegocio.enElGimnasio(ultima.toLocalDateTime()).toLocalDate()),
                    fila.getBoolean("ya_renovo"), fila.getObject("primera", LocalDate.class), fila.getObject("congelado_hasta", LocalDate.class));
        }, TenantContext.requireTenantId(), hoy.minusDays(DIAS_VENCIDOS), sucursal, sucursal);

        List<Fila> porVencer = new ArrayList<>();
        List<Fila> vencidos = new ArrayList<>();
        List<Fila> sinVenir = new ArrayList<>();
        for (Fila fila : filas) {
            LocalDate vence = fila.socio().vence();
            if (vence.isBefore(hoy)) {
                if (!fila.yaRenovo()) vencidos.add(fila);
                continue;
            }
            if (!fila.yaRenovo() && !vence.isAfter(hoy.plusDays(DIAS_POR_VENCER))) porVencer.add(fila);
            if (!fila.faltaDesde().isAfter(hoy.minusDays(DIAS_SIN_VENIR))) sinVenir.add(fila);
        }
        return new Seguimiento(
                ordenar(porVencer, Comparator.comparing(fila -> fila.socio().vence())),
                ordenar(vencidos, Comparator.comparing((Fila fila) -> fila.socio().vence()).reversed()),
                ordenar(sinVenir, Comparator.comparing(Fila::faltaDesde)));
    }

    private static List<SocioPorContactar> ordenar(List<Fila> filas, Comparator<Fila> orden) {
        return filas.stream().sorted(orden.thenComparing(fila -> fila.socio().nombre())).map(Fila::socio).toList();
    }
}
