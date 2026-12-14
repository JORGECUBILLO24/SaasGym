package ni.edu.uam.GimnasioAPI.schedulers;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.services.VencimientoMembresiaService;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Pasa a "Vencida" las membresías cuyo último día ya terminó (hora del gimnasio) y bloquea el
 * acceso del socio.
 *
 * Corre cada hora y también al arrancar la API. Antes corría solo a medianoche: en el plan free
 * de Render el servicio se duerme sin tráfico, así que a esa hora casi nunca estaba despierto y
 * las membresías quedaban "Activas" días después de vencer. Repetirlo es seguro: cada membresía
 * se reclama con un UPDATE condicional, así que se procesa y se notifica una sola vez aunque
 * corra en varias réplicas a la vez.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MembresiaScheduler {

    private final VencimientoMembresiaService vencimientoService;

    @Value("${app.membresias.revisar-al-arrancar:true}")
    private boolean revisarAlArrancar = true;

    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() {
        if (revisarAlArrancar) {
            verificarMembresiasVencidas();
        }
    }

    @Scheduled(cron = "${app.membresias.revision-cron:0 5 * * * *}",
            zone = "${APP_ZONA_HORARIA:" + FechaNegocio.ZONA_POR_DEFECTO + "}")
    public void verificarMembresiasVencidas() {
        LocalDate hoy = FechaNegocio.hoy();
        List<UUID> pendientes;
        try {
            pendientes = vencimientoService.pendientes(hoy);
        } catch (RuntimeException e) {
            log.warn("No se pudo consultar las membresías vencidas: {}", e.getMessage());
            return;
        }
        if (pendientes.isEmpty()) {
            return;
        }

        int vencidas = 0;
        int fallidas = 0;
        for (UUID id : pendientes) {
            // Cada membresía en su propia transacción: si una falla, las demás siguen y
            // las que ya se procesaron no se deshacen.
            try {
                if (vencimientoService.vencer(id, hoy)) {
                    vencidas++;
                }
            } catch (RuntimeException e) {
                fallidas++;
                log.error("No se pudo vencer la membresía {}", id, e);
            }
        }

        if (fallidas > 0) {
            log.warn("Revisión de membresías terminada con errores: {} vencidas, {} fallidas de {} encontradas.",
                    vencidas, fallidas, pendientes.size());
        } else {
            log.info("Revisión de membresías terminada: {} vencidas.", vencidas);
        }
    }
}
