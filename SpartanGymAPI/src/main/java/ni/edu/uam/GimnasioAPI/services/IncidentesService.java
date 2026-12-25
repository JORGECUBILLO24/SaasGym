package ni.edu.uam.GimnasioAPI.services;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.StackTraceElementProxy;
import ch.qos.logback.core.AppenderBase;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.email.EnviadorCorreo;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Junta los errores que llegan al log y avisa por correo a quien administra la plataforma.
 *
 * <p>Guarda la plantilla del mensaje («No se pudo cobrar a {}»), nunca los datos ni el texto de la
 * excepción: ahí pueden venir correos o cédulas. El detalle sigue en el log del servidor. Que el servidor
 * entero esté caído no se ve desde aquí: para eso está el vigilante de fuera (ver docs/OPERACION.md).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IncidentesService {

    public record Incidente(String id, String origen, String mensaje, String excepcion, int veces, Instant primeraVez, Instant ultimaVez) {}

    public record EstadoCorreo(boolean configurado, String proveedor, int pendientes, int fallidos, String ultimoError) {}

    public record SistemaResponse(EstadoCorreo correo, Instant ultimoRespaldo, List<Incidente> incidentes) {}

    private static final String PROPIO = "ni.edu.uam.GimnasioAPI";
    /** Distintos a la vez. Si se rompe todo, basta con enseñar los primeros. */
    private static final int MAXIMO = 100;

    private final JdbcTemplate jdbc;
    private final NotificacionService notificaciones;
    private final EnviadorCorreo enviadorCorreo;

    private final Map<String, Incidente> porGuardar = new ConcurrentHashMap<>();
    private final Oidor oidor = new Oidor();

    private class Oidor extends AppenderBase<ILoggingEvent> {
        @Override
        protected void append(ILoggingEvent evento) {
            if (evento.getLevel().isGreaterOrEqual(Level.ERROR)) {
                anotar(evento);
            }
        }
    }

    /** Se puede repetir: no agrega otro oyente. */
    @PostConstruct
    void escuchar() {
        LoggerContext contexto = (LoggerContext) LoggerFactory.getILoggerFactory();
        oidor.setContext(contexto);
        oidor.start();
        contexto.getLogger(Logger.ROOT_LOGGER_NAME).addAppender(oidor);
    }

    @PreDestroy
    void callar() {
        guardar();
        ((LoggerContext) LoggerFactory.getILoggerFactory()).getLogger(Logger.ROOT_LOGGER_NAME).detachAppender(oidor);
        oidor.stop();
    }

    private void anotar(ILoggingEvent evento) {
        IThrowableProxy error = evento.getThrowableProxy();
        boolean propio = evento.getLoggerName().startsWith(PROPIO);
        String excepcion = error == null ? null : nombreCorto(error.getClassName());
        String origen = error == null ? nombreCorto(evento.getLoggerName()) : lugar(error, nombreCorto(evento.getLoggerName()));
        // El mensaje de una librería ya puede traer los datos puestos (Hibernate escribe el de PostgreSQL).
        String mensaje = propio ? evento.getMessage() : "Error de " + nombreCorto(evento.getLoggerName());
        String huella = huella(origen + "|" + mensaje + "|" + excepcion);
        Instant ahora = Instant.ofEpochMilli(evento.getTimeStamp());
        if (porGuardar.size() < MAXIMO || porGuardar.containsKey(huella)) {
            porGuardar.merge(huella, new Incidente(huella, cortar(origen, 200), cortar(mensaje, 300), excepcion, 1, ahora, ahora), IncidentesService::juntar);
        }
    }

    private static Incidente juntar(Incidente viejo, Incidente nuevo) {
        return new Incidente(viejo.id(), viejo.origen(), viejo.mensaje(), viejo.excepcion(), viejo.veces() + nuevo.veces(),
                viejo.primeraVez(), nuevo.ultimaVez());
    }

    /** Pasa a la base lo que se juntó y avisa de lo que no se avisó en el último día. */
    @Scheduled(fixedDelayString = "${app.incidentes.revision-ms:60000}", initialDelayString = "${app.incidentes.revision-ms:60000}")
    public synchronized void guardar() {
        escuchar(); // por si algo reinició los logs
        List<Incidente> porAvisar = new ArrayList<>();
        for (String id : List.copyOf(porGuardar.keySet())) {
            Incidente incidente = porGuardar.remove(id);
            try {
                jdbc.update("""
                        INSERT INTO incidentes (huella, origen, mensaje, excepcion, veces, primera_vez, ultima_vez) VALUES (?, ?, ?, ?, ?, ?, ?)
                        ON CONFLICT (huella) DO UPDATE SET veces = incidentes.veces + EXCLUDED.veces, ultima_vez = EXCLUDED.ultima_vez
                        """, id, incidente.origen(), incidente.mensaje(), incidente.excepcion(), incidente.veces(),
                        Timestamp.from(incidente.primeraVez()), Timestamp.from(incidente.ultimaVez()));
                if (jdbc.update("""
                        UPDATE incidentes SET avisado_en = CURRENT_TIMESTAMP
                         WHERE huella = ? AND (avisado_en IS NULL OR avisado_en < CURRENT_TIMESTAMP - INTERVAL '1 day')
                        """, id) > 0) {
                    porAvisar.add(incidente);
                }
            } catch (RuntimeException e) {
                // Sin base no hay dónde anotarlo: se queda en memoria para la próxima vuelta.
                porGuardar.merge(id, incidente, (nuevo, viejo) -> juntar(viejo, nuevo));
                log.warn("No se pudieron guardar los incidentes: {}", e.getClass().getSimpleName());
                return;
            }
        }
        if (!porAvisar.isEmpty()) {
            avisar(porAvisar);
        }
    }

    private void avisar(List<Incidente> nuevos) {
        List<String> parrafos = new ArrayList<>();
        nuevos.stream().limit(10).forEach(incidente -> parrafos.add(incidente.mensaje() + " (" + incidente.origen() + ")"));
        parrafos.add("En la plataforma, en «Sistema», está la lista. El detalle está en el log del servidor.");
        jdbc.queryForList("""
                SELECT u.email FROM usuarios u JOIN roles r ON r.id = u.rol_id
                 WHERE u.gimnasio_id = ? AND r.nombre = 'ROLE_SUPERADMIN' AND u.activo
                """, String.class, Gimnasio.PLATAFORMA_ID)
                .forEach(correo -> notificaciones.enviarCorreoPlataforma(correo,
                        nuevos.size() == 1 ? "SaasGym: algo falló en el servidor" : "SaasGym: fallaron " + nuevos.size() + " cosas en el servidor",
                        "Algo falló en el servidor", parrafos));
    }

    public SistemaResponse sistema() {
        EstadoCorreo correo = jdbc.queryForObject("""
                SELECT COUNT(*) FILTER (WHERE estado = 'Pendiente') AS pendientes, COUNT(*) FILTER (WHERE estado = 'Fallido') AS fallidos,
                       (SELECT ultimo_error FROM correos_pendientes WHERE ultimo_error IS NOT NULL ORDER BY creado_en DESC LIMIT 1) AS ultimo_error
                  FROM correos_pendientes
                """, (fila, n) -> new EstadoCorreo(enviadorCorreo.estaConfigurado(), enviadorCorreo.nombre(), fila.getInt("pendientes"),
                fila.getInt("fallidos"), fila.getString("ultimo_error")));
        return new SistemaResponse(correo, ultimoRespaldo(), jdbc.query("SELECT * FROM incidentes ORDER BY ultima_vez DESC LIMIT 100",
                (fila, n) -> new Incidente(fila.getString("huella"), fila.getString("origen"), fila.getString("mensaje"), fila.getString("excepcion"),
                        fila.getInt("veces"), fila.getTimestamp("primera_vez").toInstant(), fila.getTimestamp("ultima_vez").toInstant())));
    }

    public SistemaResponse resolver(String id) {
        jdbc.update("DELETE FROM incidentes WHERE huella = ?", id);
        return sistema();
    }

    public SistemaResponse quitarCorreosFallidos() {
        jdbc.update("DELETE FROM correos_pendientes WHERE estado = 'Fallido'");
        return sistema();
    }

    private Instant ultimoRespaldo() {
        Timestamp ultimo = jdbc.queryForObject("SELECT MAX(terminado_en) FROM respaldos", Timestamp.class);
        return ultimo == null ? null : ultimo.toInstant();
    }

    /** Una vez al día: borra lo viejo y revisa que el respaldo automático siga llegando. */
    @Scheduled(cron = "0 40 3 * * *", zone = "${APP_ZONA_HORARIA:America/Managua}")
    public void revisionDiaria() {
        jdbc.update("DELETE FROM incidentes WHERE ultima_vez < CURRENT_TIMESTAMP - INTERVAL '30 days'");
        jdbc.update("DELETE FROM correos_pendientes WHERE estado = 'Fallido' AND creado_en < CURRENT_TIMESTAMP - INTERVAL '30 days'");
        Instant ultimo = ultimoRespaldo();
        // Si nunca hubo uno, es que todavía no se configuró: eso se ve en la pantalla, no es un fallo.
        if (ultimo != null && ultimo.isBefore(Instant.now().minusSeconds(2 * 24 * 3600))) {
            log.error("El respaldo automático lleva más de dos días sin terminar");
        }
    }

    // ---------- Utilidades ----------

    /** La primera línea nuestra: dice dónde buscar. */
    private static String lugar(IThrowableProxy error, String siNoHay) {
        for (StackTraceElementProxy linea : error.getStackTraceElementProxyArray()) {
            StackTraceElement elemento = linea.getStackTraceElement();
            if (elemento.getClassName().startsWith(PROPIO) && !elemento.getClassName().contains("$$")) {
                return nombreCorto(elemento.getClassName()) + ":" + elemento.getLineNumber();
            }
        }
        return siNoHay;
    }

    private static String nombreCorto(String clase) {
        return clase.substring(clase.lastIndexOf('.') + 1);
    }

    private static String cortar(String texto, int maximo) {
        return texto.length() > maximo ? texto.substring(0, maximo) : texto;
    }

    private static String huella(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no está disponible", e);
        }
    }
}
