package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Le escribe al dueño cuando su suscripción a SaasGym está por vencer, venció o se suspendió. Dentro del
 * panel ya se ve; esto es para quien no entra. Un correo por momento y por vencimiento: al renovar cambia
 * la fecha y vuelve a empezar.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AvisoSuscripcionService {

    /** Al estrenar esto no se le escribe a quien lleva meses suspendido. */
    private static final int DIAS_DE_AVISO_SUSPENDIDO = 7;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private enum Momento { SIETE_DIAS, TRES_DIAS, VENCIDA, SUSPENDIDA }

    private record Suscripcion(UUID gimnasio, String nombre, boolean prueba, LocalDate venceEl) {}

    private final JdbcTemplate jdbc;
    private final NotificacionService notificaciones;

    @Value("${app.membresias.revisar-al-arrancar:true}")
    private boolean revisarAlArrancar;

    @EventListener(ApplicationReadyEvent.class)
    void alArrancar() {
        if (revisarAlArrancar) {
            revisar();
        }
    }

    /** Cada hora y al arrancar: a una hora fija el servidor puede estar dormido. */
    @Scheduled(cron = "0 20 * * * *")
    public void revisar() {
        if (!notificaciones.correoConfigurado()) {
            return;
        }
        LocalDate hoy = FechaNegocio.hoy();
        List<Suscripcion> suscripciones = jdbc.query("""
                SELECT s.gimnasio_id, g.nombre_comercial, s.modalidad, s.vence_el
                  FROM suscripciones s JOIN gimnasios g ON g.id = s.gimnasio_id
                 WHERE g.activo AND s.vence_el BETWEEN ? AND ?
                """, (fila, n) -> new Suscripcion(fila.getObject("gimnasio_id", UUID.class), fila.getString("nombre_comercial"),
                        "PRUEBA".equals(fila.getString("modalidad")), fila.getObject("vence_el", LocalDate.class)),
                hoy.minusDays(ReglaSuscripcion.DIAS_DE_MARGEN + (long) DIAS_DE_AVISO_SUSPENDIDO), hoy.plusDays(ReglaSuscripcion.DIAS_DE_AVISO));
        for (Suscripcion suscripcion : suscripciones) {
            try {
                avisar(suscripcion, momento(suscripcion.venceEl(), hoy));
            } catch (RuntimeException e) {
                log.error("No se pudo avisar del vencimiento de la suscripción de {}", suscripcion.gimnasio(), e);
            }
        }
    }

    private static Momento momento(LocalDate venceEl, LocalDate hoy) {
        if (ReglaSuscripcion.suspendido(venceEl, hoy)) {
            return Momento.SUSPENDIDA;
        }
        long faltan = ReglaSuscripcion.diasRestantes(venceEl, hoy);
        return faltan < 0 ? Momento.VENCIDA : faltan <= 3 ? Momento.TRES_DIAS : Momento.SIETE_DIAS;
    }

    private void avisar(Suscripcion suscripcion, Momento momento) {
        int nuevo = jdbc.update("INSERT INTO suscripcion_avisos (gimnasio_id, vence_el, momento) VALUES (?, ?, ?) ON CONFLICT DO NOTHING",
                suscripcion.gimnasio(), suscripcion.venceEl(), momento.name());
        if (nuevo == 0) {
            return;
        }
        String que = suscripcion.prueba() ? "La prueba" : "La suscripción";
        String fecha = suscripcion.venceEl().format(FECHA);
        String corte = ReglaSuscripcion.primerDiaSuspendido(suscripcion.venceEl()).format(FECHA);
        String titulo = que + " de " + suscripcion.nombre() + switch (momento) {
            case SIETE_DIAS, TRES_DIAS -> " vence el " + fecha;
            case VENCIDA -> " venció el " + fecha;
            case SUSPENDIDA -> " venció y el acceso se suspendió";
        };
        List<String> parrafos = new ArrayList<>();
        parrafos.add(switch (momento) {
            case SIETE_DIAS, TRES_DIAS -> "Renuévala antes de esa fecha para que tu equipo y tus socios sigan entrando sin interrupciones.";
            case VENCIDA -> "Todavía puedes trabajar. Si no se renueva, el acceso se suspende el " + corte + ".";
            case SUSPENDIDA -> "Tu equipo y tus socios no pueden entrar. Tus datos siguen guardados y todo vuelve al renovar.";
        });
        parrafos.add(comoRenovar());
        jdbc.queryForList("""
                SELECT u.email FROM usuarios u JOIN roles r ON r.id = u.rol_id
                 WHERE u.gimnasio_id = ? AND r.nombre = 'ROLE_ADMIN' AND u.activo
                """, String.class, suscripcion.gimnasio())
                .forEach(correo -> notificaciones.enviarCorreoPlataforma(correo, titulo, titulo, parrafos));
    }

    /** El contacto que la plataforma puso en la página principal. */
    private String comoRenovar() {
        return jdbc.query("SELECT correo, whatsapp FROM producto_ajustes", (fila, n) -> {
            String correo = fila.getString("correo");
            String whatsapp = fila.getString("whatsapp");
            if (correo == null && whatsapp == null) {
                return null;
            }
            return "Para renovar escríbenos" + (whatsapp == null ? "" : " por WhatsApp al +" + whatsapp)
                    + (correo == null ? "" : (whatsapp == null ? " a " : " o a ") + correo) + ".";
        }).stream().filter(java.util.Objects::nonNull).findFirst()
                .orElse("Para renovar, contacta a quien te vendió la suscripción.");
    }
}
