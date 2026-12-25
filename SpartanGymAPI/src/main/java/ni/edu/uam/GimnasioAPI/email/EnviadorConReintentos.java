package ni.edu.uam.GimnasioAPI.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Insiste cuando el correo no sale. Todos se intentan tres veces seguidas; los que no llevan secretos,
 * además, se guardan y se reintentan durante unas horas ({@link #enviarOGuardar}).
 */
@Slf4j
public class EnviadorConReintentos implements EnviadorCorreo {

    /** Cuánto se espera antes de cada reintento de un correo guardado. Después se da por fallido. */
    public static final int[] ESPERAS_MINUTOS = {5, 30, 120, 720};
    private static final int INTENTOS_SEGUIDOS = 3;
    private static final int POR_VUELTA = 50;
    /** Son del correo, no del proveedor: repetirlo no lo arregla. Una clave vencida (401) sí se arregla. */
    private static final Set<Integer> SIN_REMEDIO = Set.of(400, 404, 413, 422);

    private final EnviadorCorreo proveedor;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final long pausaMs;

    public EnviadorConReintentos(EnviadorCorreo proveedor, JdbcTemplate jdbc, ObjectMapper json, long pausaMs) {
        this.proveedor = proveedor;
        this.jdbc = jdbc;
        this.json = json;
        this.pausaMs = pausaMs;
    }

    @Override
    public String nombre() {
        return proveedor.nombre();
    }

    @Override
    public boolean estaConfigurado() {
        return proveedor.estaConfigurado();
    }

    @Override
    public String remitente() {
        return proveedor.remitente();
    }

    @Override
    public boolean soportaLogoInline() {
        return proveedor.soportaLogoInline();
    }

    @Override
    public void enviar(CorreoSaliente correo) throws Exception {
        for (int intento = 1; ; intento++) {
            try {
                proveedor.enviar(correo);
                return;
            } catch (Exception e) {
                if (intento == INTENTOS_SEGUIDOS || rechazado(e)) {
                    throw e;
                }
                Thread.sleep(pausaMs * intento);
            }
        }
    }

    @Override
    public boolean enviarOGuardar(CorreoSaliente correo) {
        try {
            enviar(correo);
            return true;
        } catch (Exception e) {
            boolean fallido = SIN_REMEDIO.contains(estadoHttp(e));
            jdbc.update("""
                    INSERT INTO correos_pendientes (contenido, asunto, estado, proximo_intento, ultimo_error)
                    VALUES (?, ?, ?, CURRENT_TIMESTAMP + ? * INTERVAL '1 minute', ?)
                    """, fallido ? null : json.writeValueAsString(correo), cortar(correo.asunto()), fallido ? "Fallido" : "Pendiente",
                    ESPERAS_MINUTOS[0], motivo(e));
            log.warn("Un correo no salió ({}). {}", motivo(e), fallido ? "No se reintenta." : "Queda guardado para reintentarlo.");
            return false;
        }
    }

    @Scheduled(fixedDelayString = "${app.mail.reintento-ms:120000}", initialDelayString = "${app.mail.reintento-ms:120000}")
    public void reintentar() {
        if (!estaConfigurado()) {
            return;
        }
        for (int i = 0; i < POR_VUELTA && reintentarUno(); i++) {
            // Uno por uno: si el servidor se apaga a medias, los demás siguen guardados.
        }
    }

    private record Guardado(UUID id, String contenido, int reintentos) {}

    /** @return si había alguno que tocara */
    private boolean reintentarUno() {
        // Se aparta diez minutos antes de enviarlo: con dos servidores a la vez, solo uno lo toma.
        List<Guardado> tomado = jdbc.query("""
                UPDATE correos_pendientes SET proximo_intento = CURRENT_TIMESTAMP + INTERVAL '10 minutes', reintentos = reintentos + 1
                 WHERE id = (SELECT id FROM correos_pendientes WHERE estado = 'Pendiente' AND proximo_intento <= CURRENT_TIMESTAMP
                              ORDER BY proximo_intento LIMIT 1 FOR UPDATE SKIP LOCKED)
                RETURNING id, contenido, reintentos
                """, (fila, n) -> new Guardado(fila.getObject("id", UUID.class), fila.getString("contenido"), fila.getInt("reintentos")));
        if (tomado.isEmpty()) {
            return false;
        }
        Guardado guardado = tomado.get(0);
        try {
            proveedor.enviar(json.readValue(guardado.contenido(), CorreoSaliente.class));
            jdbc.update("DELETE FROM correos_pendientes WHERE id = ?", guardado.id());
        } catch (Exception e) {
            if (guardado.reintentos() >= ESPERAS_MINUTOS.length || SIN_REMEDIO.contains(estadoHttp(e))) {
                jdbc.update("UPDATE correos_pendientes SET estado = 'Fallido', contenido = NULL, ultimo_error = ? WHERE id = ?",
                        motivo(e), guardado.id());
                log.error("Un correo no salió después de varios intentos: {}", motivo(e));
            } else {
                jdbc.update("""
                        UPDATE correos_pendientes SET ultimo_error = ?, proximo_intento = CURRENT_TIMESTAMP + ? * INTERVAL '1 minute' WHERE id = ?
                        """, motivo(e), ESPERAS_MINUTOS[guardado.reintentos()], guardado.id());
            }
        }
        return true;
    }

    /** El proveedor contestó que no: insistir en el momento no cambia nada, salvo que esté saturado. */
    private static boolean rechazado(Exception e) {
        int estado = estadoHttp(e);
        return estado >= 400 && estado < 500 && estado != 408 && estado != 429;
    }

    private static int estadoHttp(Throwable e) {
        for (Throwable causa = e; causa != null; causa = causa.getCause()) {
            if (causa instanceof RestClientResponseException respuesta) {
                return respuesta.getStatusCode().value();
            }
        }
        return 0;
    }

    /** Sin direcciones: el proveedor a veces repite el destinatario en su respuesta. */
    private static String motivo(Exception e) {
        String mensaje = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        return cortar(mensaje.replaceAll("[^\\s\"<>:,]+@[^\\s\"<>:,]+", "(correo)"));
    }

    private static String cortar(String texto) {
        return texto.length() > 300 ? texto.substring(0, 300) : texto;
    }
}
