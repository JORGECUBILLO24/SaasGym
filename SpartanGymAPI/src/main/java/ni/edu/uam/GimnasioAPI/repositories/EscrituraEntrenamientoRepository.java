package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.util.RangoSemana;
import ni.edu.uam.GimnasioAPI.util.RepartoSemanal;
import java.util.ArrayList;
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
     * @return vacío si no cambió nada; si cambió, true cuando la serie es nueva. También lo es la
     *         que llegó ya borrada ("Deshacer" se subió antes de tiempo) y ahora se guarda: nunca
     *         había contado
     */
    public Optional<Boolean> guardarSerie(Socio socio, UUID sesionId, SerieGuardada serie, Instant ahora) {
        // xmax es 0 solo en una fila recién insertada. La subconsulta ve la fila como estaba antes de
        // esta operación; si nació borrada y nadie la tocó, sus dos fechas del servidor son iguales.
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
                RETURNING actual.xmax = 0 OR COALESCE((
                    SELECT previa.eliminada AND previa.registrada_en = previa.actualizada_en
                    FROM series_entrenamiento previa
                    WHERE previa.id = actual.id AND previa.gimnasio_id = actual.gimnasio_id
                      AND previa.socio_id = actual.socio_id), FALSE) AS nueva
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

    /**
     * Marca el ejercicio como completado si las series nuevas llegan justo ahora a las que pide la
     * rutina (una, si no dice cuántas). Se cuenta el día completo de esa rutina, no la sesión: el
     * completado es por día. Si ya se había llegado antes, no se toca: el socio pudo desmarcarlo.
     * Un ejercicio que ya no está en la rutina no se marca.
     *
     * @param nuevas series que cuentan por primera vez en este envío; un reintento no trae ninguna
     */
    public void marcarSiSeCompleto(Socio socio, UUID rutinaId, Long ejercicioId, LocalDate fecha, Collection<UUID> nuevas) {
        Optional<Integer> pedidas = seriesDelDia(socio, rutinaId, ejercicioId, fecha);
        if (pedidas.isEmpty()) {
            return;
        }
        jdbc.update("""
                INSERT INTO ejercicios_completados (gimnasio_id, rutina_id, ejercicio_id, fecha)
                SELECT r.gimnasio_id, r.id, hechas.ejercicio_id, hechas.fecha
                FROM rutinas r
                JOIN (SELECT s.rutina_id, s.fecha, x.ejercicio_id, COUNT(*) AS total,
                             COUNT(*) FILTER (WHERE x.id = ANY (?)) AS nuevas
                      FROM series_entrenamiento x
                      JOIN sesiones_entrenamiento s ON s.id = x.sesion_id
                      WHERE x.gimnasio_id = ? AND x.socio_id = ? AND x.ejercicio_id = ? AND NOT x.eliminada
                        AND s.rutina_id = ? AND s.fecha = ?
                      GROUP BY s.rutina_id, s.fecha, x.ejercicio_id) hechas
                    ON hechas.rutina_id = r.id
                WHERE r.gimnasio_id = ? AND r.socio_id = ?
                  AND hechas.total >= ?
                  AND hechas.total - hechas.nuevas < ?
                ON CONFLICT (rutina_id, ejercicio_id, fecha) DO NOTHING
                """, nuevas.toArray(UUID[]::new), socio.getGimnasioId(), socio.getUsuarioId(), ejercicioId, rutinaId, fecha,
                socio.getGimnasioId(), socio.getUsuarioId(), pedidas.get(), pedidas.get());
    }

    /**
     * Las series que pide el renglón que cubriría lo hecho ese día, con la misma regla del avance.
     * Vacío si el ejercicio ya no está en la rutina.
     */
    private Optional<Integer> seriesDelDia(Socio socio, UUID rutinaId, Long ejercicioId, LocalDate fecha) {
        record Renglon(Integer dia, int series) {
        }
        List<Renglon> renglones = jdbc.query("""
                SELECT d.dia_semana, COALESCE(d.series, 1) AS series
                FROM detalle_rutinas d
                JOIN rutinas r ON r.id = d.rutina_id
                WHERE d.rutina_id = ? AND d.ejercicio_id = ? AND r.gimnasio_id = ? AND r.socio_id = ?
                ORDER BY d.dia_semana NULLS LAST
                """, (fila, n) -> new Renglon(fila.getObject("dia_semana", Integer.class), fila.getInt("series")),
                rutinaId, ejercicioId, socio.getGimnasioId(), socio.getUsuarioId());
        if (renglones.isEmpty()) {
            return Optional.empty();
        }
        RangoSemana semana = RangoSemana.deLunesADomingo(fecha);
        List<LocalDate> fechas = new ArrayList<>(jdbc.queryForList(
                "SELECT fecha FROM ejercicios_completados WHERE rutina_id = ? AND ejercicio_id = ? AND fecha BETWEEN ? AND ?",
                LocalDate.class, rutinaId, ejercicioId, semana.inicio(), semana.fin()));
        fechas.add(fecha);
        // Si ya estaban todos cubiertos, vale lo que pide el primero.
        Renglon suyo = RepartoSemanal.repartir(renglones, Renglon::dia, fechas).getOrDefault(fecha, renglones.get(0));
        return Optional.of(suyo.series());
    }

    private static OffsetDateTime utc(Instant instante) {
        return instante.atOffset(ZoneOffset.UTC);
    }
}
