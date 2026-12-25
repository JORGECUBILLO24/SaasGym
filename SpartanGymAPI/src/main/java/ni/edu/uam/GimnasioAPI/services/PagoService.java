package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.FacturaMembresiaResponse;
import ni.edu.uam.GimnasioAPI.dto.PagoRequest;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Pago;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PagoRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.TipoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ni.edu.uam.GimnasioAPI.security.Actor;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

@Service
@RequiredArgsConstructor
public class PagoService {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private final SocioRepository socioRepository;
    private final TipoMembresiaRepository tipoMembresiaRepository;
    private final PagoRepository pagoRepository;
    private final MembresiaSocioRepository membresiaSocioRepository;
    private final UsuarioRepository usuarioRepository;
    private final ni.edu.uam.GimnasioAPI.repositories.PersonalRepository personalRepository;
    private final ConfiguracionAppService configuracionAppService;
    private final RachaService rachaService;

    // Renovacion desde el panel (recepcion/admin): el socio viene en el request.
    @Transactional
    public FacturaMembresiaResponse registrarPagoYMembresia(PagoRequest request) {
        Socio socio = socioRepository.findById(request.getIdSocio())
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
        return procesarRenovacion(socio, request.getIdTipoMembresia(), request.getMetodoPago());
    }

    private FacturaMembresiaResponse procesarRenovacion(Socio socio, Integer tipoMembresiaId, String metodoPago) {
        String metodoPagoValidado = MembresiaService.validarMetodoPago(metodoPago);
        TipoMembresia tipoMembresia = tipoMembresiaRepository.findById(tipoMembresiaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Tipo de membresía no encontrado"));
        BigDecimal precio = tipoMembresia.getPrecio();
        // Descuento por racha: se aplica en cada renovación mientras el socio mantenga la racha.
        DescuentoRacha descuento = rachaService.descuentoVigente(socio.getUsuarioId())
                .map(r -> DescuentoRacha.de(precio, r.getPorcentaje(), r.getTitulo()))
                .orElse(null);
        return activarMembresiaPagada(socio, tipoMembresia, metodoPagoValidado, precio, descuento);
    }

    /** Descuento por racha sobre el precio del plan: total = precio menos el porcentaje. */
    public record DescuentoRacha(BigDecimal precioLista, int porcentaje, BigDecimal monto, BigDecimal total, String motivo) {
        public static DescuentoRacha de(BigDecimal precio, int porcentaje, String motivo) {
            BigDecimal lista = precio.setScale(2, RoundingMode.HALF_UP);
            BigDecimal monto = lista.multiply(BigDecimal.valueOf(porcentaje)).divide(CIEN, 2, RoundingMode.HALF_UP);
            String motivoCorto = motivo != null && motivo.length() > 120 ? motivo.substring(0, 120) : motivo;
            return new DescuentoRacha(lista, porcentaje, monto, lista.subtract(monto), motivoCorto);
        }
    }

    /**
     * Registra un pago YA COBRADO y activa o extiende la membresía. Solo lo llaman flujos donde
     * alguien del personal comprobó el dinero: el cobro en mostrador y la aprobación de una
     * transferencia (TransferenciaService). Nunca directamente desde una petición del socio.
     */
    @Transactional
    public FacturaMembresiaResponse activarMembresiaPagada(Socio socio, TipoMembresia tipoMembresia,
                                                           String metodoPagoValidado, BigDecimal montoCobrado) {
        return activarMembresiaPagada(socio, tipoMembresia, metodoPagoValidado, montoCobrado, null);
    }

    /** Como el anterior, pero registra en el pago el descuento por racha (null si no hubo). */
    @Transactional
    public FacturaMembresiaResponse activarMembresiaPagada(Socio socio, TipoMembresia tipoMembresia,
                                                           String metodoPagoValidado, BigDecimal montoCobrado,
                                                           DescuentoRacha descuento) {
        if (descuento != null) {
            montoCobrado = descuento.total();
        }

        LocalDate hoy = FechaNegocio.hoy();
        Optional<MembresiaSocio> membresiaActiva = membresiaSocioRepository.findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa");
        if (membresiaSocioRepository.findFirstBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Programada").isPresent()) {
            throw new ReglaNegocioException("Este socio ya tiene una renovación pagada programada.");
        }

        boolean esPlanSiguiente = socio.getTipoMembresiaSiguiente() != null
                && socio.getTipoMembresiaSiguiente().getId().equals(tipoMembresia.getId());
        MembresiaSocio actual = membresiaActiva.orElse(null);
        boolean programar = esPlanSiguiente && actual != null
                && actual.getFechaVencimiento() != null && !actual.getFechaVencimiento().isBefore(hoy);
        LocalDate baseVencimiento = hoy;

        if (actual != null && !programar) {
            // Una renovación normal cierra la membresía activa y suma los días restantes.
            MembresiaSocio vieja = membresiaActiva.get();
            if (vieja.getFechaVencimiento() != null && vieja.getFechaVencimiento().isAfter(hoy)) {
                baseVencimiento = vieja.getFechaVencimiento();
            }
            vieja.setEstado("Renovada");
            membresiaSocioRepository.saveAndFlush(vieja);
        }

        // La membresía se cobra al precio del plan (IVA incluido): el socio paga el precio y
        // la factura desglosa el impuesto por dentro (subtotal + impuesto = total = precio).
        BigDecimal total = (montoCobrado != null ? montoCobrado : tipoMembresia.getPrecio()).setScale(2, RoundingMode.HALF_UP);
        BigDecimal tasa = obtenerTasaImpuesto();
        BigDecimal factor = BigDecimal.ONE.add(tasa.divide(CIEN, 6, RoundingMode.HALF_UP));
        BigDecimal subtotal = total.divide(factor, 2, RoundingMode.HALF_UP);
        BigDecimal impuesto = total.subtract(subtotal).setScale(2, RoundingMode.HALF_UP);

        Pago pago = new Pago();
        pago.setSocio(socio);
        pago.setMonto(total);
        pago.setMetodoPago(metodoPagoValidado);
        pago.setNumeroFactura(generarNumeroFactura());
        pago.setFechaTransaccion(LocalDateTime.now());
        pago.setCobradoPor(Actor.correo());
        if (descuento != null) {
            pago.setDescuentoPorcentaje(descuento.porcentaje());
            pago.setDescuentoMonto(descuento.monto());
            pago.setDescuentoMotivo(descuento.motivo());
        }
        pago = pagoRepository.save(pago);

        MembresiaSocio nuevaMembresia = new MembresiaSocio();
        nuevaMembresia.setSocio(socio);
        nuevaMembresia.setTipoMembresia(tipoMembresia);
        nuevaMembresia.setPago(pago);
        nuevaMembresia.setFechaInicio(programar ? actual.getFechaVencimiento().plusDays(1) : hoy);
        nuevaMembresia.setFechaVencimiento(programar
                ? actual.getFechaVencimiento().plusDays(tipoMembresia.getDuracionDias())
                : baseVencimiento.plusDays(tipoMembresia.getDuracionDias()));
        nuevaMembresia.setEstado(programar ? "Programada" : "Activa");
        nuevaMembresia.setAnteriorId(actual != null ? actual.getId() : null);
        nuevaMembresia.setPlanPedido(esPlanSiguiente);
        MembresiaSocio guardada = membresiaSocioRepository.save(nuevaMembresia);

        if (esPlanSiguiente) {
            socio.setTipoMembresiaSiguiente(null);
            socioRepository.save(socio);
        }

        // Pagar reactiva a quien estaba inactivo por vencimiento, pero no levanta una suspensión
        // puesta por administración. Un plan futuro no altera el acceso antes de su inicio.
        if (!programar && !"Suspendido".equalsIgnoreCase(socio.getEstadoAcceso())) {
            socio.setEstadoAcceso("Activo");
            socioRepository.save(socio);
        }

        return FacturaMembresiaResponse.builder()
                .id(pago.getId())
                .numeroFactura(pago.getNumeroFactura())
                .socioId(socio.getUsuarioId())
                .socio(socio.getNombres() + " " + socio.getApellidos())
                .tipoMembresia(tipoMembresia.getNombre())
                .subtotal(subtotal)
                .impuesto(impuesto)
                .total(total)
                .precioLista(descuento != null ? descuento.precioLista() : null)
                .descuento(descuento != null ? descuento.monto() : null)
                .descuentoPorcentaje(descuento != null ? descuento.porcentaje() : null)
                .descuentoMotivo(descuento != null ? descuento.motivo() : null)
                .metodoPago(pago.getMetodoPago())
                .fechaInicio(guardada.getFechaInicio())
                .fechaVencimiento(guardada.getFechaVencimiento())
                .fechaTransaccion(FechaNegocio.enElGimnasio(pago.getFechaTransaccion()))
                .build();
    }

    private BigDecimal obtenerTasaImpuesto() {
        Map<String, Object> configuracion = configuracionAppService.obtener();
        Object valor = configuracion.get("taxRate");
        try {
            return new BigDecimal(String.valueOf(valor == null ? "0" : valor));
        } catch (NumberFormatException ex) {
            return BigDecimal.ZERO;
        }
    }

    /**
     * Confirma un pago que quedó "Pendiente" (flujo de Julio, PR #12): activa su membresía.
     * Los pagos nuevos desde la app van por TransferenciaService; esto cubre los pendientes
     * que ya existan en la base.
     */
    @Transactional
    public void confirmarPago(UUID idPago) {
        confirmarPago(idPago, null);
    }

    @Transactional
    public void confirmarPago(UUID idPago, org.springframework.security.core.Authentication auth) {
        Pago pago = pagoRepository.findByIdForUpdate(idPago)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pago no encontrado"));
        if ("Confirmado".equalsIgnoreCase(pago.getEstado())) {
            return;
        }

        MembresiaSocio membresia = membresiaSocioRepository.findByPagoId(idPago)
                .orElseThrow(() -> new RecursoNoEncontradoException("Membresía pendiente no encontrada"));
        Socio socio = membresia.getSocio();
        validarSucursalPersonal(auth, socio);

        membresiaSocioRepository.findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa")
                .ifPresent(actual -> {
                    if (actual.getId().equals(membresia.getId())) {
                        return;
                    }
                    actual.setEstado("Renovada");
                    membresiaSocioRepository.saveAndFlush(actual);
                });

        pago.setEstado("Confirmado");
        pagoRepository.save(pago);
        membresia.setEstado("Activa");
        membresiaSocioRepository.save(membresia);
        if (!"Suspendido".equalsIgnoreCase(socio.getEstadoAcceso())) {
            socio.setEstadoAcceso("Activo");
            socioRepository.save(socio);
        }
    }

    private void validarSucursalPersonal(org.springframework.security.core.Authentication auth, Socio socio) {
        if (auth == null || auth.getName() == null) {
            return;
        }
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(auth.getName()).orElse(null);
        if (usuario == null || usuario.getRol() == null) {
            return;
        }
        String rol = usuario.getRol().getNombre();
        if (!"ROLE_ENTRENADOR".equals(rol) && !"ROLE_RECEPCIONISTA".equals(rol)) {
            return;
        }
        var personal = personalRepository.findById(usuario.getId()).orElse(null);
        UUID sucursalPersonal = personal != null && personal.getSucursal() != null
                ? personal.getSucursal().getId() : null;
        UUID sucursalSocio = socio.getSucursal() != null ? socio.getSucursal().getId() : null;
        if (sucursalPersonal == null || !sucursalPersonal.equals(sucursalSocio)) {
            throw new AccesoDenegadoException("El pago pertenece a otra sucursal.");
        }
    }

    private String generarNumeroFactura() {
        String fecha = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss", Locale.ROOT).format(FechaNegocio.ahora());
        return "MEM-" + fecha + "-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }
}
