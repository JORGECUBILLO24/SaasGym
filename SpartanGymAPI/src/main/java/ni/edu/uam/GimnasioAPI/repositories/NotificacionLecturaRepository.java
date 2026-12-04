package ni.edu.uam.GimnasioAPI.repositories;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class NotificacionLecturaRepository {

    private final JdbcTemplate jdbcTemplate;

    public Set<UUID> findLeidasPorUsuario(UUID usuarioId, UUID gimnasioId) {
        return new HashSet<>(jdbcTemplate.query(
                """
                SELECT notificacion_id
                FROM notificacion_lecturas
                WHERE usuario_id = ? AND gimnasio_id = ?
                """,
                (resultSet, rowNum) -> resultSet.getObject("notificacion_id", UUID.class),
                usuarioId,
                gimnasioId
        ));
    }

    public void marcarLeida(UUID notificacionId, UUID usuarioId, UUID gimnasioId) {
        jdbcTemplate.update(
                """
                INSERT INTO notificacion_lecturas (notificacion_id, usuario_id, gimnasio_id)
                VALUES (?, ?, ?)
                ON CONFLICT (notificacion_id, usuario_id) DO NOTHING
                """,
                notificacionId,
                usuarioId,
                gimnasioId
        );
    }
}
