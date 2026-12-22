package ni.edu.uam.GimnasioAPI.repositories;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.DiasRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.EventoGimnasio;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.Extra;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.PagoSuscripcion;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.PagoSuscripcionRequest;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Modalidad;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Movimiento;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Vigencia;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Lo que cada gimnasio le paga a la plataforma. En SQL directo, como PlataformaRepository: quien lo
 * usa no está en el gimnasio que consulta. Por eso cada consulta nombra el suyo.
 */
@Repository
@RequiredArgsConstructor
public class SuscripcionRepository {

    /** Un gimnasio sin fila: nadie le puso precio ni le cobra. */
    private static final Fila SIN_COBRO = new Fila(new Vigencia(Modalidad.SIN_COBRO, null), Instant.EPOCH, BigDecimal.ZERO, "NIO");

    private final JdbcTemplate jdbcTemplate;

    /** @param vigenciaCambiadaEn desde cuándo vale el vencimiento que tiene */
    public record Fila(Vigencia vigencia, Instant vigenciaCambiadaEn, BigDecimal precioBase, String monedaCobro) {}

    public Fila buscar(UUID gimnasioId) {
        return jdbcTemplate.query("""
                SELECT modalidad, vence_el, vigencia_cambiada_en, precio_base, moneda_cobro
                  FROM suscripciones WHERE gimnasio_id = ?
                """,
                (fila, numero) -> new Fila(
                        new Vigencia(Modalidad.valueOf(fila.getString("modalidad")), fila.getObject("vence_el", LocalDate.class)),
                        instante(fila, "vigencia_cambiada_en"),
                        fila.getBigDecimal("precio_base"),
                        fila.getString("moneda_cobro")),
                gimnasioId).stream().findFirst().orElse(SIN_COBRO);
    }

    /** Antes de guardar cualquier cosa: lo demás cuelga de esta fila. */
    public void asegurarFila(UUID gimnasioId) {
        jdbcTemplate.update("INSERT INTO suscripciones (gimnasio_id) VALUES (?) ON CONFLICT (gimnasio_id) DO NOTHING", gimnasioId);
    }

    public List<Extra> extras(UUID gimnasioId) {
        return jdbcTemplate.query("SELECT nombre, monto FROM suscripcion_extras WHERE gimnasio_id = ? ORDER BY posicion",
                (fila, numero) -> new Extra(fila.getString("nombre"), fila.getBigDecimal("monto")), gimnasioId);
    }

    public void guardarPrecio(UUID gimnasioId, BigDecimal precioBase, String monedaCobro, List<Extra> extras) {
        jdbcTemplate.update("UPDATE suscripciones SET precio_base = ?, moneda_cobro = ? WHERE gimnasio_id = ?",
                precioBase, monedaCobro, gimnasioId);
        jdbcTemplate.update("DELETE FROM suscripcion_extras WHERE gimnasio_id = ?", gimnasioId);
        for (int i = 0; i < extras.size(); i++) {
            jdbcTemplate.update("INSERT INTO suscripcion_extras (gimnasio_id, posicion, nombre, monto) VALUES (?, ?, ?, ?)",
                    gimnasioId, i, extras.get(i).nombre(), extras.get(i).monto());
        }
    }

    public void guardarVigencia(UUID gimnasioId, Vigencia vigencia, Instant cambiadaEn) {
        jdbcTemplate.update("UPDATE suscripciones SET modalidad = ?, vence_el = ?, vigencia_cambiada_en = ? WHERE gimnasio_id = ?",
                vigencia.modalidad().name(), vigencia.venceEl(), utc(cambiadaEn), gimnasioId);
    }

    // --- Lo que movió el vencimiento ---

    /** En el orden en que se hizo; los pagos anulados vienen marcados. */
    public List<Movimiento> movimientos(UUID gimnasioId) {
        return jdbcTemplate.query("""
                SELECT m.tipo, m.modalidad, m.vence_el, m.dias, m.desde, p.meses, p.anulado_en IS NOT NULL AS anulado
                  FROM suscripcion_movimientos m
                  LEFT JOIN suscripcion_pagos p ON p.id = m.pago_id AND p.gimnasio_id = m.gimnasio_id
                 WHERE m.gimnasio_id = ?
                 ORDER BY m.id
                """, (fila, numero) -> {
                    LocalDate desde = fila.getObject("desde", LocalDate.class);
                    return switch (fila.getString("tipo")) {
                        case "VIGENCIA" -> Movimiento.vigencia(Modalidad.valueOf(fila.getString("modalidad")),
                                fila.getObject("vence_el", LocalDate.class));
                        case "DIAS" -> Movimiento.dias(fila.getInt("dias"), desde);
                        default -> Movimiento.pago(fila.getInt("meses"), desde, fila.getBoolean("anulado"));
                    };
                }, gimnasioId);
    }

    public void anotarVigencia(UUID gimnasioId, Vigencia vigencia) {
        jdbcTemplate.update("INSERT INTO suscripcion_movimientos (gimnasio_id, tipo, modalidad, vence_el) VALUES (?, 'VIGENCIA', ?, ?)",
                gimnasioId, vigencia.modalidad().name(), vigencia.venceEl());
    }

    public void anotarDias(UUID gimnasioId, DiasRequest request, LocalDate desde) {
        jdbcTemplate.update("INSERT INTO suscripcion_movimientos (gimnasio_id, tipo, dias, desde, clave) VALUES (?, 'DIAS', ?, ?, ?)",
                gimnasioId, request.dias(), desde, request.clave());
    }

    /** Los días que se dieron con esa clave, si ya se usó. */
    public Optional<Integer> diasPorClave(UUID gimnasioId, UUID clave) {
        return jdbcTemplate.query("SELECT dias FROM suscripcion_movimientos WHERE gimnasio_id = ? AND clave = ?",
                (fila, numero) -> fila.getInt("dias"), gimnasioId, clave).stream().findFirst();
    }

    // --- Pagos ---

    public PagoSuscripcion anotarPago(UUID gimnasioId, PagoSuscripcionRequest request, String nota, String moneda,
                                      LocalDate desde, Usuario autor, Instant ahora) {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO suscripcion_pagos (id, gimnasio_id, clave, fecha, monto, moneda, metodo, meses, nota,
                                               registrado_por, registrado_por_correo, registrado_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, gimnasioId, request.clave(), request.fecha(), request.monto(), moneda, request.metodo(), request.meses(),
                nota, autor.getId(), autor.getEmail(), utc(ahora));
        jdbcTemplate.update("INSERT INTO suscripcion_movimientos (gimnasio_id, tipo, pago_id, desde) VALUES (?, 'PAGO', ?, ?)",
                gimnasioId, id, desde);
        return pago(gimnasioId, id).orElseThrow();
    }

    public void anularPago(UUID gimnasioId, UUID pagoId, String motivo, Usuario autor, Instant ahora) {
        jdbcTemplate.update("""
                UPDATE suscripcion_pagos SET anulado_por = ?, anulado_por_correo = ?, anulado_en = ?, anulado_motivo = ?
                 WHERE gimnasio_id = ? AND id = ? AND anulado_en IS NULL
                """, autor.getId(), autor.getEmail(), utc(ahora), motivo, gimnasioId, pagoId);
    }

    /** Del más nuevo al más viejo, con los anulados. */
    public List<PagoSuscripcion> pagos(UUID gimnasioId) {
        return jdbcTemplate.query("SELECT * FROM suscripcion_pagos WHERE gimnasio_id = ? ORDER BY registrado_en DESC, id",
                SuscripcionRepository::pago, gimnasioId);
    }

    public Optional<PagoSuscripcion> pago(UUID gimnasioId, UUID pagoId) {
        return jdbcTemplate.query("SELECT * FROM suscripcion_pagos WHERE gimnasio_id = ? AND id = ?",
                SuscripcionRepository::pago, gimnasioId, pagoId).stream().findFirst();
    }

    public Optional<PagoSuscripcion> pagoPorClave(UUID gimnasioId, UUID clave) {
        return jdbcTemplate.query("SELECT * FROM suscripcion_pagos WHERE gimnasio_id = ? AND clave = ?",
                SuscripcionRepository::pago, gimnasioId, clave).stream().findFirst();
    }

    private static PagoSuscripcion pago(ResultSet fila, int numero) throws SQLException {
        Instant anuladoEn = instante(fila, "anulado_en");
        return new PagoSuscripcion(
                fila.getObject("id", UUID.class),
                fila.getObject("fecha", LocalDate.class),
                fila.getBigDecimal("monto"),
                fila.getString("moneda"),
                fila.getString("metodo"),
                fila.getInt("meses"),
                fila.getString("nota"),
                fila.getString("registrado_por_correo"),
                instante(fila, "registrado_en"),
                anuladoEn != null,
                fila.getString("anulado_por_correo"),
                anuladoEn,
                fila.getString("anulado_motivo"));
    }

    // --- Historial ---

    /** @param autor null si pasó solo, al cumplirse la fecha */
    public void anotarEvento(UUID gimnasioId, String tipo, Usuario autor, Instant cuando, String detalle) {
        jdbcTemplate.update("""
                INSERT INTO plataforma_eventos (gimnasio_id, tipo, autor_id, autor_correo, ocurrido_en, detalle)
                VALUES (?, ?, ?, ?, ?, ?)
                """, gimnasioId, tipo, autor == null ? null : autor.getId(), autor == null ? null : autor.getEmail(), utc(cuando),
                detalle == null || detalle.length() <= 600 ? detalle : detalle.substring(0, 599) + "…");
    }

    /**
     * Los últimos, del más nuevo al más viejo, junto con los enlaces de acceso generados. De un enlace
     * sale quién lo generó y cuándo; para quién era se ve solo en «Restaurar acceso».
     */
    public List<EventoGimnasio> historial(UUID gimnasioId, int limite) {
        return jdbcTemplate.query("""
                SELECT tipo, autor_correo, ocurrido_en, detalle
                  FROM (SELECT id, tipo, autor_correo, ocurrido_en, detalle FROM plataforma_eventos WHERE gimnasio_id = ?
                        UNION ALL
                        SELECT 0, 'ENLACE_GENERADO', generado_por_correo, generado_en, NULL
                          FROM enlaces_acceso_generados WHERE gimnasio_id = ?) eventos
                 ORDER BY ocurrido_en DESC, id DESC
                 LIMIT ?
                """,
                (fila, numero) -> new EventoGimnasio(fila.getString("tipo"), fila.getString("autor_correo"),
                        instante(fila, "ocurrido_en"), fila.getString("detalle")),
                gimnasioId, gimnasioId, limite);
    }

    private static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }

    private static Instant instante(ResultSet fila, String columna) throws SQLException {
        OffsetDateTime hora = fila.getObject(columna, OffsetDateTime.class);
        return hora == null ? null : hora.toInstant();
    }
}
