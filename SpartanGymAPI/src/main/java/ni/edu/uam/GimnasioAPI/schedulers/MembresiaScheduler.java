package ni.edu.uam.GimnasioAPI.schedulers;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.services.TenantLookupService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.UUID;

@Slf4j // Para poder imprimir mensajes bonitos en la consola
@Component
@RequiredArgsConstructor
public class MembresiaScheduler {

    private static final String TIPO_AVISO_VENCIMIENTO = "VENCIMIENTO";
    private static final String TITULO_AVISO_VENCIMIENTO = "Membresía próxima a vencer";
    private static final DateTimeFormatter FORMATO_FECHA_AVISO = DateTimeFormatter.ofPattern("dd/MM");

    private final MembresiaSocioRepository membresiaRepository;
    private final NotificacionRepository notificacionRepository;
    private final SocioRepository socioRepository;
    private final NotificacionService notificacionService;
    private final TenantLookupService tenantLookupService;
    private final PlatformTransactionManager transactionManager;

    // "0 0 0 * * *" significa: Todos los días a las 00:00 (Medianoche)
    // Para hacer pruebas rápidas podrías usar @Scheduled(fixedRate = 60000) que corre cada 1 minuto
    @Scheduled(cron = "0 0 0 * * *")
    public void verificarMembresiasVencidas() {
        for (UUID gimnasioId : tenantLookupService.listarGimnasiosActivos()) {
            TenantContext.setTenant(gimnasioId);
            try {
                new TransactionTemplate(transactionManager).executeWithoutResult(
                        status -> verificarMembresiasVencidasDelGimnasio(gimnasioId)
                );
            } catch (RuntimeException e) {
                log.error("No se pudieron revisar las membresías vencidas del gimnasio {}: {}",
                        gimnasioId, e.getMessage(), e);
            } finally {
                TenantContext.clear();
            }
        }
    }

    @Scheduled(cron = "0 0 8 * * *")
    public void notificarMembresiasPorVencer() {
        for (UUID gimnasioId : tenantLookupService.listarGimnasiosActivos()) {
            TenantContext.setTenant(gimnasioId);
            try {
                new TransactionTemplate(transactionManager).executeWithoutResult(
                        status -> notificarMembresiasPorVencerDelGimnasio(gimnasioId)
                );
            } catch (RuntimeException e) {
                log.error("No se pudieron revisar las membresías próximas a vencer del gimnasio {}: {}",
                        gimnasioId, e.getMessage(), e);
            } finally {
                TenantContext.clear();
            }
        }
    }

    private void notificarMembresiasPorVencerDelGimnasio(UUID gimnasioId) {
        LocalDate fechaVencimiento = LocalDate.now().plusDays(3);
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

    private void verificarMembresiasVencidasDelGimnasio(UUID gimnasioId) {
        log.info("Iniciando revisión automática de membresías vencidas del gimnasio {}...", gimnasioId);

        // Buscamos las que están "Activas" pero su fecha de vencimiento es ANTES de hoy
        List<MembresiaSocio> vencidas = membresiaRepository.findByEstadoAndFechaVencimientoBefore("Activa", LocalDate.now());

        int contador = 0;
        int fallidas = 0;
        for (MembresiaSocio membresia : vencidas) {
            // Cada socio se procesa aislado: si uno falla (dato corrupto, lo que sea), el
            // resto del lote de esa noche debe seguir igual. Antes una excepcion ac + su rollback
            // dejaba a todos los que venian despues en la lista sin vencer, sin que quedara
            // ningun rastro de que el proceso se corto a mitad de camino.
            try {
                // 1. Vencemos la membresía
                membresia.setEstado("Vencida");
                membresiaRepository.save(membresia);

                // 2. Le bloqueamos el torniquete al socio
                Socio socio = membresia.getSocio();
                MembresiaSocio programada = membresiaRepository
                        .findFirstBySocioUsuarioIdAndEstadoAndFechaInicioLessThanEqual(
                                socio.getUsuarioId(), "Programada", LocalDate.now())
                        .orElse(null);
                if (programada != null) {
                    membresiaRepository.saveAndFlush(membresia);
                    programada.setEstado("Activa");
                    membresiaRepository.saveAndFlush(programada);
                    if (!"Suspendido".equalsIgnoreCase(socio.getEstadoAcceso())) {
                        socio.setEstadoAcceso("Activo");
                        socioRepository.save(socio);
                    }
                    contador++;
                    log.info("Membresía programada activada para el socio: {} {}", socio.getNombres(), socio.getApellidos());
                    continue;
                }

                // Una suspensión administrativa se mantiene aunque la membresía venza.
                if (!"Suspendido".equalsIgnoreCase(socio.getEstadoAcceso())) {
                    socio.setEstadoAcceso("Inactivo");
                    socioRepository.save(socio);
                }

                contador++;
                log.info("Membresía vencida para el socio: {} {}", socio.getNombres(), socio.getApellidos());

                notificacionService.registrarNotificacion(
                        socio.getUsuario(),
                        "alerta",
                        "Membresía vencida",
                        "Tu membresía ha vencido. Acércate a recepción para renovarla."
                );
                notificacionService.enviarCorreoVencimiento(
                        gimnasioId, socio.getUsuario().getEmail(), socio.getNombres()
                );
            } catch (Exception e) {
                fallidas++;
                log.error("No se pudo vencer la membresía {} (socio {})",
                        membresia.getId(),
                        membresia.getSocio() != null ? membresia.getSocio().getUsuarioId() : null,
                        e);
            }
        }

        if (fallidas > 0) {
            log.warn("Revisión terminada en gimnasio {} con errores: {} actualizadas, {} fallidas de {} encontradas.",
                    gimnasioId, contador, fallidas, vencidas.size());
        } else {
            log.info("Revisión terminada en gimnasio {}. Membresías actualizadas: {}",
                    gimnasioId, contador);
        }
    }
}