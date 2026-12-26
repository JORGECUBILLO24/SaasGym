package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.AsistenciaQrTokenResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.services.ClaveAccesoService.Clave;
import ni.edu.uam.GimnasioAPI.util.DibujoQr;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * Una puerta enseña el QR del gimnasio en su pantalla y espera a que un socio lo escanee con la app. Quién pasa y
 * qué queda anotado lo decide AsistenciaService, igual que con el QR de recepción.
 */
@Service
@RequiredArgsConstructor
public class PuertaService {

    /** Cada espera ocupa un hilo del servidor. Con el cupo lleno se responde enseguida y la puerta vuelve a preguntar. */
    static final int MAXIMO_ESPERANDO = 50;
    private static final int ESPERA_MAXIMA = 20;
    private static final long PAUSA_MS = 500;
    private static final int MAXIMO_QR = 3;

    private static final EntradaPorPuerta ESPERANDO = new EntradaPorPuerta("ESPERANDO", null, false, null);
    private static final EntradaPorPuerta VENCIDO = new EntradaPorPuerta("VENCIDO", null, false, null);

    /** Un código gastado queda en la entrada del día o, si ya había entrado, en sus reingresos. */
    private static final String QUIEN_LO_USO = """
            SELECT a.estado_acceso, split_part(btrim(s.nombres), ' ', 1) AS nombre
              FROM asistencias a JOIN socios s ON s.usuario_id = a.socio_id
             WHERE a.gimnasio_id = ? AND (a.qr_token_hash = ? OR a.id =
                   (SELECT r.asistencia_id FROM asistencia_reingresos r WHERE r.qr_token_hash = ? AND r.gimnasio_id = ?))
             ORDER BY a.estado_acceso = 'Permitido' DESC LIMIT 1
            """;

    private final AsistenciaService asistencias;
    private final QrWebSessionStore sesiones;
    private final ConfiguracionAppService configuracion;
    private final JdbcTemplate jdbc;

    final Semaphore cupo = new Semaphore(MAXIMO_ESPERANDO);

    /** @param color el del gimnasio; null si no eligió uno */
    public record DatosPuerta(String puerta, String gimnasio, String color) {
    }

    /** @param imagen el QR listo para mostrarlo */
    public record QrPuerta(UUID sesion, String imagen, long segundos) {
    }

    /**
     * @param estado ESPERANDO si nadie lo escaneó, USADO si alguien lo hizo, VENCIDO si ninguno de esos QR sirve ya
     * @param qr     cuál escanearon
     * @param abrir  si quien lo escaneó puede pasar
     * @param socio  su primer nombre, para saludarlo
     */
    public record EntradaPorPuerta(String estado, UUID qr, boolean abrir, String socio) {
    }

    public DatosPuerta datos(Clave puerta) {
        String gimnasio = jdbc.queryForObject("SELECT nombre_comercial FROM gimnasios WHERE id = ?", String.class, puerta.gimnasioId());
        return new DatosPuerta(puerta.nombre(), gimnasio, configuracion.obtener().get("accentColor") instanceof String color ? color : null);
    }

    public QrPuerta nuevoQr(Clave puerta) {
        AsistenciaQrTokenResponse qr = asistencias.generarQrPuerta(puerta.id());
        return new QrPuerta(qr.getSessionId(), DibujoQr.enPng(qr.getToken()), qr.getTtlSegundos());
    }

    /**
     * Responde en cuanto alguien escanea uno de esos QR, o al cabo de esos segundos. Sin transacción: mientras
     * espera no retiene ninguna conexión a la base.
     *
     * @param qrs el que está en la pantalla y, un rato más, el que acaba de cambiar
     */
    public EntradaPorPuerta esperarEntrada(Clave puerta, List<UUID> qrs, int segundos) {
        if (qrs.isEmpty() || qrs.size() > MAXIMO_QR) {
            throw new ReglaNegocioException("Pregunta por entre 1 y " + MAXIMO_QR + " códigos.");
        }
        long hasta = System.nanoTime() + TimeUnit.SECONDS.toNanos(Math.min(segundos, ESPERA_MAXIMA));
        boolean puedeEsperar = cupo.tryAcquire();
        try {
            EntradaPorPuerta entrada = mirar(puerta, qrs);
            while (puedeEsperar && entrada == ESPERANDO && System.nanoTime() < hasta) {
                Thread.sleep(PAUSA_MS);
                entrada = mirar(puerta, qrs);
            }
            return entrada;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return ESPERANDO;
        } finally {
            if (puedeEsperar) {
                cupo.release();
            }
        }
    }

    private EntradaPorPuerta mirar(Clave puerta, List<UUID> qrs) {
        boolean algunoSirve = false;
        for (UUID qr : qrs) {
            // Solo los suyos: de los de otra puerta o los de recepción no se entera.
            QrWebSessionStore.Session sesion = sesiones.buscar(qr)
                    .filter(s -> s.puerta().equals(Optional.of(puerta.id()))).orElse(null);
            if (sesion == null) {
                continue;
            }
            Optional<EntradaPorPuerta> entrada = jdbc.query(QUIEN_LO_USO,
                    (fila, i) -> new EntradaPorPuerta("USADO", qr, "Permitido".equals(fila.getString("estado_acceso")), fila.getString("nombre")),
                    puerta.gimnasioId(), sesion.tokenHash(), sesion.tokenHash(), puerta.gimnasioId()).stream().findFirst();
            if (entrada.isPresent()) {
                return entrada.get();
            }
            algunoSirve |= !sesion.expirado();
        }
        return algunoSirve ? ESPERANDO : VENCIDO;
    }
}
