package ni.edu.uam.GimnasioAPI.repositories;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PromocionDtos.PromocionRequest;
import ni.edu.uam.GimnasioAPI.dto.PromocionDtos.PromocionResponse;
import ni.edu.uam.GimnasioAPI.util.Descuento.Tipo;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Las promociones que ofrece la plataforma. No son de ningún gimnasio. */
@Repository
@RequiredArgsConstructor
public class PromocionRepository {

    private static final String PROMOCIONES = """
            SELECT m.*, p.nombre AS plan,
                   (SELECT COUNT(*) FROM suscripciones s
                     WHERE s.promocion_id = m.id AND (s.descuento_hasta IS NULL OR s.descuento_hasta >= ?)) AS gimnasios
              FROM promociones_plataforma m
              LEFT JOIN planes_plataforma p ON p.id = m.plan_id
            """;

    private final JdbcTemplate jdbcTemplate;

    public List<PromocionResponse> listar(LocalDate hoy) {
        return jdbcTemplate.query(PROMOCIONES + " ORDER BY m.activa DESC, m.termina_el NULLS LAST, LOWER(m.nombre)",
                PromocionRepository::promocion, hoy);
    }

    public Optional<PromocionResponse> buscar(UUID id, LocalDate hoy) {
        return jdbcTemplate.query(PROMOCIONES + " WHERE m.id = ?", PromocionRepository::promocion, hoy, id).stream().findFirst();
    }

    public UUID crear(PromocionRequest promocion) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO promociones_plataforma
                    (nombre, tipo, valor, moneda, meses, plan_id, empieza_el, termina_el, publica, activa)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, UUID.class, promocion.nombre().trim(), promocion.tipo().name(), promocion.valor(), promocion.moneda(),
                promocion.meses(), promocion.planId(), promocion.empiezaEl(), promocion.terminaEl(), promocion.publica(),
                promocion.activa());
    }

    public void actualizar(UUID id, PromocionRequest promocion) {
        jdbcTemplate.update("""
                UPDATE promociones_plataforma
                   SET nombre = ?, tipo = ?, valor = ?, moneda = ?, meses = ?, plan_id = ?, empieza_el = ?, termina_el = ?,
                       publica = ?, activa = ?
                 WHERE id = ?
                """, promocion.nombre().trim(), promocion.tipo().name(), promocion.valor(), promocion.moneda(),
                promocion.meses(), promocion.planId(), promocion.empiezaEl(), promocion.terminaEl(), promocion.publica(),
                promocion.activa(), id);
    }

    /** Quien ya la tiene conserva su descuento: es una copia. */
    public void eliminar(UUID id) {
        jdbcTemplate.update("DELETE FROM promociones_plataforma WHERE id = ?", id);
    }

    private static PromocionResponse promocion(ResultSet fila, int numero) throws SQLException {
        return new PromocionResponse(fila.getObject("id", UUID.class), fila.getString("nombre"), Tipo.valueOf(fila.getString("tipo")),
                fila.getBigDecimal("valor"), fila.getString("moneda"), fila.getObject("meses", Integer.class),
                fila.getObject("plan_id", UUID.class), fila.getString("plan"), fila.getObject("empieza_el", LocalDate.class),
                fila.getObject("termina_el", LocalDate.class), fila.getBoolean("publica"), fila.getBoolean("activa"),
                fila.getLong("gimnasios"));
    }
}
