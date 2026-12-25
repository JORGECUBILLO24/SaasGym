package ni.edu.uam.GimnasioAPI.repositories;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.AjustesResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/** La única fila de producto_ajustes: contacto de ventas y política de reembolso. */
@Repository
@RequiredArgsConstructor
public class ProductoRepository {

    private final JdbcTemplate jdbcTemplate;

    public AjustesResponse ajustes() {
        return jdbcTemplate.queryForObject("SELECT * FROM producto_ajustes WHERE id = 1", (fila, numero) -> {
            OffsetDateTime cuando = fila.getObject("actualizado_en", OffsetDateTime.class);
            return new AjustesResponse(fila.getString("correo"), fila.getString("whatsapp"), fila.getString("politica_reembolso"),
                    fila.getBoolean("politica_publicada"), fila.getObject("politica_cambiada_el", LocalDate.class),
                    fila.getString("actualizado_por_correo"), cuando == null ? null : cuando.toInstant());
        });
    }

    public void guardar(String correo, String whatsapp, String politica, boolean publicada, LocalDate cambiadaEl,
                        String autor, Instant ahora) {
        jdbcTemplate.update("""
                UPDATE producto_ajustes
                   SET correo = ?, whatsapp = ?, politica_reembolso = ?, politica_publicada = ?, politica_cambiada_el = ?,
                       actualizado_por_correo = ?, actualizado_en = ?
                 WHERE id = 1
                """, correo, whatsapp, politica, publicada, cambiadaEl, autor, ahora.atOffset(ZoneOffset.UTC));
    }
}
