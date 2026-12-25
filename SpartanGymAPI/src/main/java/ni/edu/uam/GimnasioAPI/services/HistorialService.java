package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.security.CambiosDePeticion;
import ni.edu.uam.GimnasioAPI.security.CambiosDePeticion.Cambio;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Quién cambió qué y cuándo. Solo se agrega: desde la aplicación no hay forma de editarlo ni borrarlo. */
@Slf4j
@Service
@RequiredArgsConstructor
public class HistorialService {

    private static final int POR_PAGINA = 50;
    private static final TypeReference<List<Cambio>> CAMBIOS = new TypeReference<>() {
    };

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public record Registro(long id, OffsetDateTime fecha, String quien, String rol, String accion, String sobre, List<Cambio> cambios) {
    }

    public record Pagina(List<Registro> registros, boolean hayMas) {
    }

    /** No interrumpe a nadie: el cambio ya está hecho cuando se anota. */
    public void anotar(String quien, String rol, String accion, String personaId, CambiosDePeticion peticion) {
        try {
            String sobre = peticion == null ? null : peticion.sobre();
            if (sobre == null && personaId != null) {
                sobre = nombreDe(personaId);
            }
            List<Cambio> cambios = peticion == null ? List.of() : peticion.cambios();
            jdbc.update("INSERT INTO historial_cambios (gimnasio_id, quien, rol, accion, sobre, cambios) VALUES (?, ?, ?, ?, ?, ?)",
                    TenantContext.requireTenantId(), quien, rol, accion,
                    sobre == null || sobre.length() <= 200 ? sobre : sobre.substring(0, 200),
                    cambios.isEmpty() ? null : json.writeValueAsString(cambios));
        } catch (RuntimeException e) {
            log.error("No se pudo anotar en el historial «{}» de {}", accion, quien, e);
        }
    }

    private String nombreDe(String id) {
        return jdbc.queryForList("""
                SELECT COALESCE(s.nombres || ' ' || s.apellidos, p.nombres || ' ' || p.apellidos, u.email)
                  FROM usuarios u LEFT JOIN socios s ON s.usuario_id = u.id LEFT JOIN personal p ON p.usuario_id = u.id
                 WHERE u.id = ?::uuid AND u.gimnasio_id = ?""", String.class, id, TenantContext.requireTenantId()).stream().findFirst().orElse(null);
    }

    /** @param antesDe el id del último que ya se vio, para seguir hacia atrás */
    @Transactional(readOnly = true)
    public Pagina buscar(LocalDate desde, LocalDate hasta, String texto, Long antesDe) {
        if (desde != null && hasta != null && hasta.isBefore(desde)) {
            throw new ReglaNegocioException("La fecha «hasta» va después de «desde».");
        }
        StringBuilder sql = new StringBuilder("SELECT * FROM historial_cambios WHERE gimnasio_id = ?");
        List<Object> datos = new ArrayList<>(List.of((Object) TenantContext.requireTenantId()));
        if (desde != null) {
            sql.append(" AND fecha >= ?");
            datos.add(desde.atStartOfDay(FechaNegocio.zona()).toOffsetDateTime());
        }
        if (hasta != null) {
            sql.append(" AND fecha < ?");
            datos.add(hasta.plusDays(1).atStartOfDay(FechaNegocio.zona()).toOffsetDateTime());
        }
        if (texto != null && !texto.isBlank()) {
            // Se busca el texto tal cual: % y _ no son comodines.
            sql.append(" AND STRPOS(LOWER(CONCAT_WS(' ', quien, accion, sobre)), LOWER(?)) > 0");
            datos.add(texto.trim());
        }
        if (antesDe != null) {
            sql.append(" AND id < ?");
            datos.add(antesDe);
        }
        datos.add(POR_PAGINA + 1);
        List<Registro> filas = jdbc.query(sql + " ORDER BY id DESC LIMIT ?", (rs, i) -> new Registro(rs.getLong("id"),
                rs.getObject("fecha", OffsetDateTime.class).atZoneSameInstant(FechaNegocio.zona()).toOffsetDateTime(), rs.getString("quien"),
                rs.getString("rol"), rs.getString("accion"), rs.getString("sobre"),
                rs.getString("cambios") == null ? List.of() : json.readValue(rs.getString("cambios"), CAMBIOS)), datos.toArray());
        boolean hayMas = filas.size() > POR_PAGINA;
        return new Pagina(hayMas ? filas.subList(0, POR_PAGINA) : filas, hayMas);
    }
}
