package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Vence UNA membresía en su propia transacción.
 *
 * Antes todo el lote nocturno compartía una sola transacción: si un socio fallaba, la
 * transacción quedaba marcada para rollback y al final se deshacían también los que sí se
 * habían procesado, aunque el try/catch del bucle hiciera parecer lo contrario. Por eso este
 * trabajo vive en un bean aparte (el proxy de @Transactional no aplica a llamadas internas).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class VencimientoMembresiaService {

    private final MembresiaSocioRepository membresiaRepository;
    private final SocioRepository socioRepository;
    private final NotificacionService notificacionService;

    @Transactional(readOnly = true)
    public List<UUID> pendientes(LocalDate hoy) {
        return membresiaRepository.idsActivasVencidasAntesDe(hoy);
    }

    /**
     * Debe llamarse con el tenant del gimnasio ya fijado (TenantContext).
     *
     * @return true si esta llamada procesó la membresía; false si ya no estaba Activa y vencida
     *         (la procesó otra réplica o el socio renovó mientras tanto).
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean vencer(UUID gimnasioId, UUID membresiaId, LocalDate hoy) {
        if (membresiaRepository.marcarVencida(membresiaId, hoy) == 0) {
            return false;
        }
        MembresiaSocio membresia = membresiaRepository.findById(membresiaId)
                .orElseThrow(() -> new IllegalStateException("Membresía desaparecida: " + membresiaId));
        Socio socio = membresia.getSocio();

        // Renovación ya pagada que empieza hoy o antes: entra en vigor sin cortar el acceso.
        // El UPDATE de arriba ya dejó la vieja en Vencida, así que el índice "una sola Activa
        // por socio" se respeta.
        MembresiaSocio programada = membresiaRepository
                .findFirstBySocioUsuarioIdAndEstadoAndFechaInicioLessThanEqual(socio.getUsuarioId(), "Programada", hoy)
                .orElse(null);
        if (programada != null) {
            programada.setEstado("Activa");
            membresiaRepository.saveAndFlush(programada);
            if (!"Suspendido".equalsIgnoreCase(socio.getEstadoAcceso())) {
                socio.setEstadoAcceso("Activo");
                socioRepository.save(socio);
            }
            log.info("Membresía programada {} activada para el socio {} {}", programada.getId(),
                    socio.getNombres(), socio.getApellidos());
            return true;
        }

        // Una suspensión administrativa se mantiene aunque la membresía venza.
        if (!"Suspendido".equalsIgnoreCase(socio.getEstadoAcceso())) {
            socio.setEstadoAcceso("Inactivo");
            socioRepository.save(socio);
        }

        notificacionService.registrarNotificacion(
                socio.getUsuario(),
                "alerta",
                "Membresía vencida",
                "Tu membresía ha vencido. Acércate a recepción para renovarla."
        );

        String correo = socio.getUsuario().getEmail();
        String nombre = socio.getNombres();
        // El correo sale solo si el cambio quedó guardado: si la transacción se deshace, el
        // socio no debe recibir un aviso de algo que no pasó.
        despuesDeConfirmar(() -> notificacionService.enviarCorreoVencimiento(gimnasioId, correo, nombre));

        log.info("Membresía {} vencida para el socio {} {}", membresiaId, socio.getNombres(), socio.getApellidos());
        return true;
    }

    private static void despuesDeConfirmar(Runnable accion) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    accion.run();
                }
            });
        } else {
            accion.run();
        }
    }
}
