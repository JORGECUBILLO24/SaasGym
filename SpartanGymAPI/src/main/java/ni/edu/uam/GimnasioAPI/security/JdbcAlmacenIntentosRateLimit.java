package ni.edu.uam.GimnasioAPI.security;

import ni.edu.uam.GimnasioAPI.exceptions.DemasiadosIntentosException;
import org.springframework.jdbc.core.ConnectionCallback;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.ByteBuffer;
import java.sql.PreparedStatement;
import java.util.HexFormat;

@Repository
public class JdbcAlmacenIntentosRateLimit implements AlmacenIntentosRateLimit {

    private static final long LIMPIEZA_RETENCION_MS = 2 * 60 * 60 * 1000L;
    private static final long LIMPIEZA_INTERVALO_MS = 60 * 60 * 1000L;
    private static final String ESTADO_SQL = """
            WITH reloj AS (
                SELECT (EXTRACT(EPOCH FROM clock_timestamp()) * 1000)::BIGINT AS ahora_ms
            )
            SELECT COUNT(intento.id) AS cantidad,
                   MIN(intento.intento_en_ms) AS primer_intento_ms,
                   reloj.ahora_ms
            FROM reloj
            LEFT JOIN auth_rate_limit_intentos intento
              ON intento.clave_hash = ?
             AND intento.intento_en_ms > reloj.ahora_ms - ?
            GROUP BY reloj.ahora_ms
            """;

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transacciones;

    public JdbcAlmacenIntentosRateLimit(
            JdbcTemplate jdbcTemplate,
            PlatformTransactionManager transactionManager
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.transacciones = new TransactionTemplate(transactionManager);
    }

    @Override
    public void registrar(String claveHash, LimitadorIntentos.Regla regla) {
        transacciones.executeWithoutResult(status -> {
            bloquearClave(claveHash);
            Estado estado = obtenerEstado(claveHash, regla.ventanaSegundos());
            if (estado.cantidad() >= regla.maximo()) {
                throw new DemasiadosIntentosException(segundosRestantes(estado, regla.ventanaSegundos()));
            }
            jdbcTemplate.update("""
                    INSERT INTO auth_rate_limit_intentos (clave_hash, intento_en_ms)
                    VALUES (?, (EXTRACT(EPOCH FROM clock_timestamp()) * 1000)::BIGINT)
                    """, claveHash);
        });
    }

    @Override
    public void verificar(String claveHash, LimitadorIntentos.Regla regla) {
        transacciones.executeWithoutResult(status -> {
            bloquearClave(claveHash);
            Estado estado = obtenerEstado(claveHash, regla.ventanaSegundos());
            if (estado.cantidad() >= regla.maximo()) {
                throw new DemasiadosIntentosException(segundosRestantes(estado, regla.ventanaSegundos()));
            }
        });
    }

    @Override
    public void reiniciar(String claveHash) {
        transacciones.executeWithoutResult(status -> {
            bloquearClave(claveHash);
            jdbcTemplate.update("DELETE FROM auth_rate_limit_intentos WHERE clave_hash = ?", claveHash);
        });
    }

    @Override
    @Scheduled(fixedDelay = LIMPIEZA_INTERVALO_MS, initialDelay = LIMPIEZA_INTERVALO_MS)
    public void limpiarAntiguos() {
        jdbcTemplate.update("""
                DELETE FROM auth_rate_limit_intentos
                WHERE intento_en_ms <= (EXTRACT(EPOCH FROM clock_timestamp()) * 1000)::BIGINT - ?
                """, LIMPIEZA_RETENCION_MS);
    }

    private void bloquearClave(String claveHash) {
        long idBloqueo = ByteBuffer.wrap(HexFormat.of().parseHex(claveHash)).getLong();
        jdbcTemplate.execute((ConnectionCallback<Void>) connection -> {
            try (PreparedStatement statement = connection.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
                statement.setLong(1, idBloqueo);
                statement.execute();
            }
            return null;
        });
    }

    private Estado obtenerEstado(String claveHash, long ventanaSegundos) {
        long ventanaMs = ventanaSegundos * 1000L;
        return jdbcTemplate.queryForObject(ESTADO_SQL, (resultSet, rowNumber) -> {
            long primerIntento = resultSet.getLong("primer_intento_ms");
            Long primerIntentoMs = resultSet.wasNull() ? null : primerIntento;
            return new Estado(
                    resultSet.getLong("cantidad"),
                    primerIntentoMs,
                    resultSet.getLong("ahora_ms")
            );
        }, claveHash, ventanaMs);
    }

    private static long segundosRestantes(Estado estado, long ventanaSegundos) {
        long restanteMs = estado.primerIntentoMs() + ventanaSegundos * 1000L - estado.ahoraMs();
        return Math.max(1, (restanteMs + 999) / 1000);
    }

    private record Estado(long cantidad, Long primerIntentoMs, long ahoraMs) {}
}
