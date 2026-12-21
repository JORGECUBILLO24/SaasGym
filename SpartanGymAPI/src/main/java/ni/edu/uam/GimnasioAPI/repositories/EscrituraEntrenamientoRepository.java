package ni.edu.uam.GimnasioAPI.repositories;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SerieGuardada;
import ni.edu.uam.GimnasioAPI.models.Socio;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Escrituras del registro de entrenamiento. Es SQL nativo porque insertar y actualizar tienen
 * que ser una sola operación: así dos envíos a la vez no duplican.
 *
 * El SQL nativo NO pasa por el filtro de @TenantId. Por eso cada consulta sobre datos de un
 * socio lleva gimnasio_id y socio_id a mano, y los dos salen del socio de la sesión.
 */
@Repository
@RequiredArgsConstructor
public class EscrituraEntrenamientoRepository {

    private final JdbcTemplate jdbc;

    /** Una sesión que sí es de este socio. */
    public record SesionPropia(UUID id, UUID rutinaId, LocalDate fecha) {
    }

    /**
     * Pone en fila los envíos de un mismo socio hasta el final de la transacción. Sin esto, dos
     * envíos a la vez contarían cada uno solo sus series y ninguno vería completo el ejercicio.
     */
    public void bloquearEnviosDe(Socio socio) {
        jdbc.queryForList("SELECT 1 FROM socios WHERE usuario_id = ? AND gimnasio_id = ? FOR NO KEY UPDATE",
                socio.getUsuarioId(), socio.getGimnasioId());
    }

    /** El catálogo es común a todos los gimnasios. */
    public Set<Long> ejerciciosQueExisten(Collection<Long> ids) {
        return new HashSet<>(jdbc.query("SELECT id FROM ejercicios WHERE id = ANY (?)",
                (fila, n) -> fila.getLong("id"), (Object) ids.toArray(Long[]::new)));
    }

    /**
     * Crea la sesión si no existe. Una rutina que no existe o no es del socio queda en nulo: no
     * se pierden las series ni se revela si esa rutina existe.
     *
     * @return true si se creó ahora
     */
    public boolean crearSesion(Socio socio, UUID id, UUID rutinaId, Instant iniciadaEn, LocalDate fecha, Instant ahora) {
        return jdbc.update("""
                INSERT INTO sesiones_entrenamiento
                    (id, gimnasio_id, socio_id, rutina_id, rutina_nombre, iniciada_en, fecha, creada_en)
                SELECT nueva.id, nueva.gimnasio_id, nueva.socio_id, r.id, r.nombre, nueva.iniciada_en, nueva.fecha, nueva.creada_en
                FROM (VALUES (?::uuid, ?::uuid, ?::uuid, ?::uuid, ?::timestamptz, ?::date, ?::timestamptz))
                    AS nueva (id, gimnasio_id, socio_id, rutina_id, iniciada_en, fecha, creada_en)
                LEFT JOIN rutinas r ON r.id = nueva.rutina_id
                    AND r.gimnasio_id = nueva.gimnasio_id AND r.socio_id = nueva.socio_id
                ON CONFLICT (id) DO NOTHING
                """, id, socio.getGimnasioId(), socio.getUsuarioId(), rutinaId, utc(iniciadaEn), fecha, utc(ahora)) == 1;
    }

    /** Vacío si ese id no existe o es de otra persona. */
    public Optional<SesionPropia> buscarSesion(Socio socio, UUID id) {
        return jdbc.query("""
                SELECT id, rutina_id, fecha FROM sesiones_entrenamiento
                WHERE id = ? AND gimnasio_id = ? AND socio_id = ?
                """, (fila, n) -> new SesionPropia(fila.getObject("id", UUID.class),
                        fila.getObject("rutina_id", UUID.class), fila.getObject("fecha", LocalDate.class)),
                id, socio.getGimnasioId(), socio.getUsuarioId()).stream().findFirst();
    }

    /** @return true si la sesión no tenía ninguna serie y se borró */
    public boolean borrarSesionSiEstaVacia(Socio socio, UUID id) {
        return jdbc.update("""
                DELETE FROM sesiones_entrenamiento s
                WHERE s.id = ? AND s.gimnasio_id = ? AND s.socio_id = ?
                  AND NOT EXISTS (SELECT 1 FROM series_entrenamiento x WHERE x.sesion_id = s.id)
                """, id, socio.getGimnasioId(), socio.getUsuarioId()) == 1;
    }

    /**
     * Inserta la serie o, si ya existe, la corrige. Solo corrige la del mismo socio y ejercicio y
     * con una revisión mayor. La sesión y la hora en que se hizo quedan como la primera vez.
     *
     * @return vacío si no cambió nada; si cambió, true cuando la serie es nueva
     */
    public Optional<Boolean> guardarSerie(Socio socio, UUID sesionId, SerieGuardada serie, Instant ahora) {
        // xmax es 0 solo en una fila recién insertada: PostgreSQL lo usa para marcar la versión anterior.
        return jdbc.query("""
                INSERT INTO series_entrenamiento AS actual
                    (id, gimnasio_id, socio_id, sesion_id, ejercicio_id, numero, peso_kg, repeticiones,
                     realizada_en, revision, eliminada, registrada_en, actualizada_en)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (id) DO UPDATE SET
                    numero = EXCLUDED.numero,
                    peso_kg = EXCLUDED.peso_kg,
                    repeticiones = EXCLUDED.repeticiones,
                    revision = EXCLUDED.revision,
                    eliminada = EXCLUDED.eliminada,
                    actualizada_en = EXCLUDED.actualizada_en
                WHERE actual.gimnasio_id = EXCLUDED.gimnasio_id
                  AND actual.socio_id = EXCLUDED.socio_id
                  AND actual.ejercicio_id = EXCLUDED.ejercicio_id
                  AND actual.revision < EXCLUDED.revision
                RETURNING (xmax = 0) AS nueva
                """, (fila, n) -> fila.getBoolean("nueva"),
                serie.id(), socio.getGimnasioId(), socio.getUsuarioId(), sesionId, serie.ejercicioId(), serie.numero(),
                serie.pesoKg(), serie.repeticiones(), utc(serie.realizadaEn()), serie.revision(), serie.eliminada(),
                utc(ahora), utc(ahora)).stream().findFirst();
    }

    /** Vacío si ese id no existe o es de otra persona. */
    public Optional<SerieGuardada> buscarSerie(Socio socio, UUID id) {
        return jdbc.query("""
                SELECT id, ejercicio_id, numero, peso_kg, repeticiones, realizada_en, revision, eliminada
                FROM series_entrenamiento
                WHERE id = ? AND gimnasio_id = ? AND socio_id = ?
                """, (fila, n) -> new SerieGuardada(fila.getObject("id", UUID.class), fila.getLong("ejercicio_id"),
                        fila.getInt("numero"), fila.getBigDecimal("peso_kg"), fila.getInt("repeticiones"),
                        fila.getObject("realizada_en", OffsetDateTime.class).toInstant(),
                        fila.getInt("revision"), fila.getBoolean("eliminada")),
                id, socio.getGimnasioId(), socio.getUsuarioId()).stream().findFirst();
    }

    private static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }
}
