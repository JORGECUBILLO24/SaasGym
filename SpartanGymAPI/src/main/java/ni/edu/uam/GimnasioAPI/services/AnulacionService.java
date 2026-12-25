package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.dto.MovimientoFinancieroResponse;
import ni.edu.uam.GimnasioAPI.dto.PagoOperacionResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.MovimientoFinanciero;
import ni.edu.uam.GimnasioAPI.models.Pago;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.MovimientoFinancieroRepository;
import ni.edu.uam.GimnasioAPI.repositories.PagoRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.security.Actor;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

/** Deshacer un cobro sin borrarlo: deja de sumar y queda quién, cuándo y por qué. Las ventas, en VentaProductoService. */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnulacionService {

    private final PagoRepository pagoRepository;
    private final MembresiaSocioRepository membresiaRepository;
    private final SocioRepository socioRepository;
    private final MovimientoFinancieroRepository movimientoRepository;
    private final NotificacionService notificacionService;
    private final CongelacionService congelacionService;
    private final FacturaFiscalService facturaFiscal;

    static String motivoValido(String motivo) {
        String limpio = motivo == null ? "" : motivo.trim();
        if (limpio.length() < 3) {
            throw new ReglaNegocioException("Escribe el motivo de la anulación.");
        }
        return limpio.length() > 255 ? limpio.substring(0, 255) : limpio;
    }

    /** Anula el cobro y su membresía. La que estaba antes vuelve con la fecha que tenía. */
    @Transactional
    public PagoOperacionResponse anularPago(UUID idPago, String motivo) {
        String limpio = motivoValido(motivo);
        Pago pago = pagoRepository.findByIdForUpdate(idPago)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pago no encontrado"));
        if (!"Confirmado".equalsIgnoreCase(pago.getEstado())) {
            throw new ConflictoException("Este pago ya está " + pago.getEstado().toLowerCase() + ".");
        }
        membresiaRepository.findByPagoId(idPago).ifPresent(this::cancelar);

        pago.setEstado("Anulado");
        pago.setAnuladoEn(LocalDateTime.now());
        pago.setAnuladoPor(Actor.correo());
        pago.setAnuladoMotivo(limpio);
        pagoRepository.save(pago);
        facturaFiscal.anularDe(idPago, null, limpio);
        avisar(pago);
        return PagoOperacionResponse.desde(pago);
    }

    private void cancelar(MembresiaSocio membresia) {
        if (membresiaRepository.existsByAnteriorIdAndEstadoNot(membresia.getId(), "Cancelada")) {
            throw new ConflictoException("Este socio tiene un cobro posterior a este. Anula primero el más reciente.");
        }
        boolean daAcceso = !"Programada".equals(membresia.getEstado());
        // Se guarda ya: solo puede haber una Activa por socio.
        membresia.setEstado("Cancelada");
        membresiaRepository.saveAndFlush(membresia);

        Socio socio = membresia.getSocio();
        MembresiaSocio anterior = membresia.getAnteriorId() == null ? null
                : membresiaRepository.findById(membresia.getAnteriorId()).orElse(null);
        if (anterior != null && "Renovada".equals(anterior.getEstado())) {
            // Los días que se congeló la anulada son del socio, no del cobro.
            anterior.setFechaVencimiento(anterior.getFechaVencimiento().plusDays(congelacionService.pasarA(membresia.getId(), anterior.getId())));
            anterior.setEstado(anterior.getFechaVencimiento().isBefore(FechaNegocio.hoy()) ? "Vencida" : "Activa");
            membresiaRepository.saveAndFlush(anterior);
        }
        if (daAcceso && !"Suspendido".equalsIgnoreCase(socio.getEstadoAcceso())) {
            socio.setEstadoAcceso(anterior != null && "Activa".equals(anterior.getEstado()) ? "Activo" : "Inactivo");
        }
        if (daAcceso && (anterior == null || !"Activa".equals(anterior.getEstado()))) {
            socio.setCongeladoDesde(null);
            socio.setCongeladoHasta(null);
        }
        if (membresia.isPlanPedido() && socio.getTipoMembresiaSiguiente() == null) {
            socio.setTipoMembresiaSiguiente(membresia.getTipoMembresia());
        }
        socioRepository.save(socio);
    }

    private void avisar(Pago pago) {
        try {
            notificacionService.registrarNotificacion(pago.getSocio().getUsuario(), "pago", "Pago anulado",
                    "Se anuló el cobro de tu membresía (" + pago.getNumeroFactura() + "). Si tienes dudas, pregunta en recepción.");
        } catch (RuntimeException e) {
            log.warn("No se pudo avisar la anulación del pago {}: {}", pago.getId(), e.getMessage());
        }
    }

    @Transactional
    public MovimientoFinancieroResponse anularMovimiento(UUID id, String motivo) {
        String limpio = motivoValido(motivo);
        MovimientoFinanciero movimiento = movimientoRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Movimiento no encontrado"));
        if (movimiento.getVentaId() != null) {
            throw new ConflictoException("Este ingreso es de una venta: anula la venta en Tienda para que vuelva el stock.");
        }
        if (movimiento.getAnuladoEn() != null) {
            throw new ConflictoException("Este movimiento ya está anulado.");
        }
        movimiento.setAnuladoEn(LocalDateTime.now());
        movimiento.setAnuladoPor(Actor.correo());
        movimiento.setAnuladoMotivo(limpio);
        return MovimientoFinancieroResponse.desde(movimientoRepository.save(movimiento));
    }
}
