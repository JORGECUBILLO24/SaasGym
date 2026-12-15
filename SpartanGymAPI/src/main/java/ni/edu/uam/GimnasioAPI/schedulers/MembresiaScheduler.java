package ni.edu.uam.GimnasioAPI.schedulers;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.services.TenantLookupService;
import ni.edu.uam.GimnasioAPI.services.VencimientoMembresiaService;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

/**
 * Procesos automáticos de membresías, gimnasio por gimnasio (cada uno bajo su tenant):
 *
 * - Vencimiento: pasa a "Vencida" las membresías cuyo último día ya terminó (hora del
 *   gimnasio), activa la renovación programada si la hay o bloquea el acceso si no.
 * - Aviso: tres días antes del vencimiento, notificación y correo al socio.
 *
 * Ambos corren también al arrancar la API: en el plan free de Render el servicio se duerme sin
 * tráfico y a la hora programada casi nunca estaba despierto. Repetirlos es seguro: cada
 * membresía se vence con un UPDATE condicional (una sola vez aunque haya varias réplicas) y el
 * aviso no se repite si ya existe.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MembresiaScheduler {

    private static final String TIPO_AVISO_VENCIMIENTO = "VENCIMIENTO";
    private static final String TITULO_AVISO_VENCIMIENTO = "Membresía próxima a vencer";
    private static final DateTimeFormatter FORMATO_FECHA_AVISO = DateTimeFormatter.ofPattern("dd/MM");

    private final VencimientoMembresiaService vencimientoService;
    private final MembresiaSocioRepository membresiaRepository;
    private final NotificacionRepository notificacionRepository;
    private final NotificacionService notificacionService;
    private final TenantLookupService tenantLookupService;
    private final PlatformTransactionManager transactionManager;

    @Value("${app.membresias.revisar-al-arrancar:true}")
    private boolean revisarAlArrancar = true;

    @EventListener(ApplicationReadyEvent.class)
    public void alArrancar() {
        if (!revisarAlArrancar) {
            return;
        }
        verificarMembresiasVencidas();
        notificarMembresiasPorVencer();
    }

    @Scheduled(cron = "${app.membresias.revision-cron:0 5 * * * *}",
            zone = "${APP_ZONA_HORARIA:" + FechaNegocio.ZONA_POR_DEFECTO + "}")
    public void verificarMembresiasVencidas() {
        LocalDate hoy = FechaNegocio.hoy();
        for (UUID gimnasioId : gimnasios()) {
            TenantContext.setTenant(gimnasioId);
            try {
                verificarMembresiasVencidasDelGimnasio(gimnasioId, hoy);
            } catch (RuntimeException e) {
                log.error("No se pudieron revisar las membresías vencidas del gimnasio {}: {}",
                        gimnasioId, e.getMessage(), e);
            } finally {
                TenantContext.clear();
            }
        }
    }

    @Scheduled(cron = "0 0 8 * * *", zone = "${APP_ZONA_HORARIA:" + FechaNegocio.ZONA_POR_DEFECTO + "}")
    public void notificarMembresiasPorVencer() {
        LocalDate fechaVencimiento = FechaNegocio.hoy().plusDays(3);
        for (UUID gimnasioId : gimnasios()) {
            TenantContext.setTenant(gimnasioId);
            try {
                new TransactionTemplate(transactionManager).executeWithoutResult(
                        status -> notificarMembresiasPorVencerDelGimnasio(gimnasioId, fechaVencimiento)
                );
            } catch (RuntimeException e) {
                log.error("No se pudieron revisar las membresías próximas a vencer del gimnasio {}: {}",
                        gimnasioId, e.getMessage(), e);
            } finally {
                TenantContext.clear();
            }
        }
    }

    private List<UUID> gimnasios() {
        try {
            return tenantLookupService.listarGimnasiosActivos();
        } catch (RuntimeException e) {
            log.warn("No se pudo consultar la lista de gimnasios: {}", e.getMessage());
            return List.of();
        }
    }

    private void verificarMembresiasVencidasDelGimnasio(UUID gimnasioId, LocalDate hoy) {
        List<UUID> pendientes = vencimientoService.pendientes(hoy);
        if (pendientes.isEmpty()) {
            return;
        }
        int procesadas = 0;
        int fallidas = 0;
        for (UUID id : pendientes) {
            // Cada membresía en su propia transacción: si una falla, las demás siguen y las que
            // ya se procesaron no se deshacen.
            try {
                if (vencimientoService.vencer(gimnasioId, id, hoy)) {
                    procesadas++;
                }
            } catch (RuntimeException e) {
                fallidas++;
                log.error("No se pudo vencer la membresía {} del gimnasio {}", id, gimnasioId, e);
            }
        }
        if (fallidas > 0) {
            log.warn("Revisión del gimnasio {} con errores: {} procesadas, {} fallidas de {}.",
                    gimnasioId, procesadas, fallidas, pendientes.size());
        } else {
            log.info("Revisión del gimnasio {} terminada: {} membresías procesadas.", gimnasioId, procesadas);
        }
    }

    private void notificarMembresiasPorVencerDelGimnasio(UUID gimnasioId, LocalDate fechaVencimiento) {
        List<MembresiaSocio> porVencer = membresiaRepository
                .findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc("Activa", fechaVencimiento);

        for (MembresiaSocio membresia : porVencer) {
            try {
                Socio socio = membresia.getSocio();
                Usuario usuario = socio.getUsuario();
                String mensaje = "Tu membresía vence el "
                        + membresia.getFechaVencimiento().format(FORMATO_FECHA_AVISO)
                        + (socio.getTipoMembresiaSiguiente() == null ? "" : ". El plan elegido para el próximo período es "
                        + socio.getTipoMembresiaSiguiente().getNombre())
                        + ". Renuévala en recepción";
                if (notificacionRepository.existsByUsuarioIdAndTipoAndMensaje(
                        usuario.getId(), TIPO_AVISO_VENCIMIENTO, mensaje)) {
                    continue;
                }

                notificacionService.registrarNotificacion(
                        usuario, TIPO_AVISO_VENCIMIENTO, TITULO_AVISO_VENCIMIENTO, mensaje
                );
                notificacionService.enviarCorreoProximoVencimiento(
                        gimnasioId, usuario.getEmail(), socio.getNombres(), membresia.getFechaVencimiento()
                );
            } catch (Exception e) {
                log.error("No se pudo notificar el próximo vencimiento de la membresía {} (socio {})",
                        membresia.getId(),
                        membresia.getSocio() != null ? membresia.getSocio().getUsuarioId() : null,
                        e);
            }
        }
    }
}
