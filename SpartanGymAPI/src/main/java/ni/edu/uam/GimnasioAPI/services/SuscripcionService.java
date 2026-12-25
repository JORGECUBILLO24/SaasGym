package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.AnularPagoRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.AvisoSuscripcionResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.DescuentoAplicado;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.DiasRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.Reembolso;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.ReembolsoRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.EventoGimnasio;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.Extra;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.PagoRegistradoResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.PagoSuscripcion;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.PagoSuscripcionRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.PrecioRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.SuscripcionDetalle;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.VigenciaRequest;
import ni.edu.uam.GimnasioAPI.exceptions.ConfirmarSuspensionException;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PlataformaRepository;
import ni.edu.uam.GimnasioAPI.repositories.SuscripcionRepository;
import ni.edu.uam.GimnasioAPI.repositories.SuscripcionRepository.ReembolsoGuardado;
import ni.edu.uam.GimnasioAPI.repositories.SuscripcionRepository.Fila;
import ni.edu.uam.GimnasioAPI.util.Descuento;
import ni.edu.uam.GimnasioAPI.util.Descuento.Tipo;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Estado;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Modalidad;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Movimiento;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Vigencia;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Lo que cada gimnasio le paga a la plataforma. Cada cambio bloquea la fila del gimnasio: dos a la
 * vez van uno detrás del otro, y el segundo ve lo que dejó el primero.
 *
 * <p>La suspensión por pago no toca {@code gimnasios.activo}: esa es la manual, que solo quita la
 * plataforma. Un gimnasio puede tener las dos.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SuscripcionService {

    private static final int MAXIMO_EVENTOS = 200;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final GimnasioRepository gimnasioRepository;
    private final SuscripcionRepository suscripcionRepository;
    private final PlataformaRepository plataformaRepository;

    // --- Consultas ---

    @Transactional(readOnly = true)
    public SuscripcionDetalle detalle(UUID gimnasioId) {
        Fila fila = suscripcionRepository.buscar(gimnasioId);
        List<Extra> extras = suscripcionRepository.extras(gimnasioId);
        BigDecimal subtotal = total(fila.precioBase(), extras);
        LocalDate hoy = FechaNegocio.hoy();
        LocalDate venceEl = fila.vigencia().venceEl();
        LocalDate suspendidoDesde = ReglaSuscripcion.suspendido(venceEl, hoy)
                ? ReglaSuscripcion.suspendidoDesde(venceEl, fila.vigenciaCambiadaEn(), FechaNegocio.zona()) : null;
        return new SuscripcionDetalle(
                ReglaSuscripcion.estado(fila.vigencia().modalidad(), venceEl, hoy),
                fila.vigencia().modalidad() == Modalidad.PRUEBA,
                venceEl,
                venceEl == null ? null : ReglaSuscripcion.diasRestantes(venceEl, hoy),
                Descuento.aplicar(subtotal, fila.descuento(), hoy),
                fila.monedaCobro(),
                ReglaSuscripcion.porDarDeBaja(suspendidoDesde, hoy),
                fila.vigencia().modalidad(),
                fila.precioBase(),
                extras,
                venceEl == null ? null : ReglaSuscripcion.primerDiaSuspendido(venceEl),
                suspendidoDesde,
                subtotal,
                fila.descuento() == null || !fila.descuento().vigente(hoy) ? null
                        : new DescuentoAplicado(fila.promocionId(), fila.descuento().nombre(), fila.descuento().tipo(),
                                fila.descuento().valor(), fila.descuento().rebaja(subtotal), fila.descuento().hasta()));
    }

    @Transactional(readOnly = true)
    public List<PagoSuscripcion> pagos(UUID gimnasioId) {
        return suscripcionRepository.pagos(gimnasioId);
    }

    /**
     * La suspensión por pago nadie la hace: ocurre al cumplirse la fecha. Mientras dura se muestra
     * calculada, y queda anotada cuando termina.
     */
    @Transactional(readOnly = true)
    public List<EventoGimnasio> historial(UUID gimnasioId) {
        List<EventoGimnasio> historial = new ArrayList<>(suscripcionRepository.historial(gimnasioId, MAXIMO_EVENTOS));
        Fila fila = suscripcionRepository.buscar(gimnasioId);
        if (ReglaSuscripcion.suspendido(fila.vigencia().venceEl(), FechaNegocio.hoy())) {
            Instant desde = inicioSuspension(fila);
            int lugar = 0;
            while (lugar < historial.size() && historial.get(lugar).fecha().isAfter(desde)) {
                lugar++;
            }
            historial.add(lugar, new EventoGimnasio("SUSPENDIDO_POR_PAGO", null, desde, detalleSuspension(fila.vigencia())));
        }
        return historial;
    }

    /** Lo que ve el dueño en su panel, desde 7 días antes. */
    @Transactional(readOnly = true)
    public AvisoSuscripcionResponse aviso(UUID gimnasioId) {
        Vigencia vigencia = suscripcionRepository.buscar(gimnasioId).vigencia();
        LocalDate hoy = FechaNegocio.hoy();
        Estado estado = ReglaSuscripcion.estado(vigencia.modalidad(), vigencia.venceEl(), hoy);
        if (estado != Estado.POR_VENCER && estado != Estado.VENCIDO) {
            return new AvisoSuscripcionResponse(false, null, null, null, null, null);
        }
        return new AvisoSuscripcionResponse(true, estado, vigencia.modalidad() == Modalidad.PRUEBA, vigencia.venceEl(),
                ReglaSuscripcion.diasRestantes(vigencia.venceEl(), hoy), ReglaSuscripcion.primerDiaSuspendido(vigencia.venceEl()));
    }

    // --- Cambios ---

    /** Dentro del alta del gimnasio: si el alta falla, tampoco queda la prueba. */
    @Transactional
    public void iniciarPrueba(UUID gimnasioId, Usuario autor) {
        bloquear(gimnasioId);
        Vigencia prueba = new Vigencia(Modalidad.PRUEBA, FechaNegocio.hoy().plusDays(ReglaSuscripcion.DIAS_DE_PRUEBA));
        Instant ahora = FechaNegocio.instante();
        suscripcionRepository.anotarVigencia(gimnasioId, prueba);
        suscripcionRepository.guardarVigencia(gimnasioId, prueba, ahora);
        suscripcionRepository.anotarEvento(gimnasioId, "GIMNASIO_REGISTRADO", autor, ahora,
                "En prueba hasta el " + FECHA.format(prueba.venceEl()) + ".");
    }

    @Transactional
    public SuscripcionDetalle cambiarPrecio(UUID gimnasioId, PrecioRequest request, Usuario autor) {
        Fila antes = bloquear(gimnasioId);
        List<Extra> extrasAntes = suscripcionRepository.extras(gimnasioId);
        BigDecimal base = dosDecimales(request.precioBase());
        List<Extra> extras = request.extras().stream()
                .map(extra -> new Extra(extra.nombre().trim(), dosDecimales(extra.monto())))
                .toList();
        // Lo guardado y lo que llega tienen dos decimales: comparar así no ve cambios donde no los hay.
        if (dosDecimales(antes.precioBase()).equals(base) && antes.monedaCobro().equals(request.monedaCobro())
                && extrasAntes.equals(extras)) {
            return detalle(gimnasioId);
        }
        suscripcionRepository.guardarPrecio(gimnasioId, base, request.monedaCobro(), extras);
        String desglose = extras.isEmpty() ? "sin extras" : extras.stream()
                .map(extra -> extra.nombre() + " " + extra.monto()).collect(Collectors.joining(", "));
        suscripcionRepository.anotarEvento(gimnasioId, "PRECIO_CAMBIADO", autor, FechaNegocio.instante(),
                "De %s %s a %s %s al mes. Base %s; %s.".formatted(
                        total(antes.precioBase(), extrasAntes), antes.monedaCobro(),
                        total(base, extras), request.monedaCobro(), base, desglose));
        Descuento descuento = antes.descuento();
        if (descuento != null && descuento.tipo() == Tipo.MONTO && !antes.monedaCobro().equals(request.monedaCobro())) {
            // Era un monto en la otra moneda, y aquí no se convierte nada.
            quitar(gimnasioId, antes, autor, " Se quitó porque estaba en " + antes.monedaCobro() + ".");
        }
        return detalle(gimnasioId);
    }

    /** Reemplaza el que tuviera. Repetir el mismo no hace nada. */
    @Transactional
    public SuscripcionDetalle ponerDescuento(UUID gimnasioId, UUID promocionId, String nombre, Tipo tipo, BigDecimal valor,
                                             Integer meses, Usuario autor) {
        Fila antes = bloquear(gimnasioId);
        LocalDate hoy = FechaNegocio.hoy();
        Descuento nuevo = new Descuento(nombre, tipo, dosDecimales(valor), Descuento.hasta(meses, antes.vigencia().venceEl(), hoy));
        if (nuevo.equals(antes.descuento()) && Objects.equals(promocionId, antes.promocionId())) {
            return detalle(gimnasioId);
        }
        suscripcionRepository.guardarDescuento(gimnasioId, promocionId, nuevo);
        suscripcionRepository.anotarEvento(gimnasioId, "DESCUENTO_APLICADO", autor, FechaNegocio.instante(),
                describir(nuevo, antes.monedaCobro()) + "."
                        + (antes.descuento() == null || !antes.descuento().vigente(hoy) ? ""
                        : " Antes: " + describir(antes.descuento(), antes.monedaCobro()) + "."));
        return detalle(gimnasioId);
    }

    @Transactional
    public SuscripcionDetalle quitarDescuento(UUID gimnasioId, Usuario autor) {
        Fila antes = bloquear(gimnasioId);
        if (antes.descuento() != null) {
            quitar(gimnasioId, antes, autor, "");
        }
        return detalle(gimnasioId);
    }

    private void quitar(UUID gimnasioId, Fila antes, Usuario autor, String porQue) {
        suscripcionRepository.guardarDescuento(gimnasioId, null, null);
        // Uno que ya terminó no se le quita a nadie.
        if (antes.descuento().vigente(FechaNegocio.hoy())) {
            suscripcionRepository.anotarEvento(gimnasioId, "DESCUENTO_QUITADO", autor, FechaNegocio.instante(),
                    describir(antes.descuento(), antes.monedaCobro()) + "." + porQue);
        }
    }

    /** Pasa a cobro, a prueba o a sin cobro, o corrige la fecha. Manda sobre los pagos anteriores. */
    @Transactional
    public SuscripcionDetalle cambiarVigencia(UUID gimnasioId, VigenciaRequest request, Usuario autor) {
        Fila antes = bloquear(gimnasioId);
        LocalDate hoy = FechaNegocio.hoy();
        boolean sinCobro = request.modalidad() == Modalidad.SIN_COBRO;
        if (sinCobro != (request.venceEl() == null)) {
            throw new ReglaNegocioException(sinCobro ? "Un gimnasio sin cobro no lleva fecha." : "Indica hasta qué día tiene servicio.");
        }
        if (!sinCobro && (request.venceEl().isAfter(hoy.plusYears(5)) || request.venceEl().isBefore(hoy.minusYears(1)))) {
            throw new ReglaNegocioException("Revisa la fecha: está demasiado lejos.");
        }
        Vigencia nueva = new Vigencia(request.modalidad(), request.venceEl());
        // Aunque sea la fecha que ya tiene, se anota: fijada a mano, anular un pago de antes ya no la mueve.
        List<Movimiento> movimientos = suscripcionRepository.movimientos(gimnasioId);
        if (!movimientos.isEmpty()
                && movimientos.get(movimientos.size() - 1).equals(Movimiento.vigencia(nueva.modalidad(), nueva.venceEl()))) {
            return detalle(gimnasioId);
        }
        suscripcionRepository.anotarVigencia(gimnasioId, nueva);
        recalcular(gimnasioId, antes, Boolean.TRUE.equals(request.confirmarSuspension()), autor, "VIGENCIA_CAMBIADA", "");
        return detalle(gimnasioId);
    }

    @Transactional
    public SuscripcionDetalle darDias(UUID gimnasioId, DiasRequest request, Usuario autor) {
        Fila antes = bloquear(gimnasioId);
        Integer yaDados = suscripcionRepository.diasPorClave(gimnasioId, request.clave()).orElse(null);
        if (yaDados != null) {
            if (!yaDados.equals(request.dias())) {
                throw claveConOtrosDatos();
            }
            return detalle(gimnasioId);
        }
        if (antes.vigencia().modalidad() == Modalidad.SIN_COBRO) {
            throw new ConflictoException("Este gimnasio no tiene cobro: no hay una fecha que extender.");
        }
        suscripcionRepository.anotarDias(gimnasioId, request, desdeCuando(antes.vigencia()));
        String nota = limpio(request.nota());
        recalcular(gimnasioId, antes, false, autor, "DIAS_AGREGADOS",
                (request.dias() == 1 ? "1 día. " : request.dias() + " días. ") + (nota == null ? "" : nota + ". "));
        return detalle(gimnasioId);
    }

    /** Un pago y si se acaba de crear; false = la clave ya se había usado y es el mismo de antes. */
    public record ResultadoPago(PagoRegistradoResponse respuesta, boolean nuevo) {}

    @Transactional
    public ResultadoPago registrarPago(UUID gimnasioId, PagoSuscripcionRequest request, Usuario autor) {
        Fila antes = bloquear(gimnasioId);
        String nota = limpio(request.nota());
        PagoSuscripcion repetido = suscripcionRepository.pagoPorClave(gimnasioId, request.clave()).orElse(null);
        if (repetido != null) {
            if (!mismoPago(repetido, request, nota)) {
                throw claveConOtrosDatos();
            }
            return new ResultadoPago(new PagoRegistradoResponse(repetido, detalle(gimnasioId)), false);
        }
        LocalDate hoy = FechaNegocio.hoy();
        if (request.fecha().isAfter(hoy)) {
            throw new ReglaNegocioException("La fecha del pago no puede ser futura.");
        }
        if (request.fecha().isBefore(hoy.minusYears(1))) {
            throw new ReglaNegocioException("Revisa la fecha del pago: tiene más de un año.");
        }
        PagoSuscripcion pago = suscripcionRepository.anotarPago(gimnasioId, request, nota, antes.monedaCobro(),
                desdeCuando(antes.vigencia()), autor, FechaNegocio.instante());
        recalcular(gimnasioId, antes, false, autor, "PAGO_REGISTRADO", describir(pago) + ". ");
        return new ResultadoPago(new PagoRegistradoResponse(pago, detalle(gimnasioId)), true);
    }

    /** El pago no se borra: queda con quién lo anuló, cuándo y por qué. Repetirlo no hace nada. */
    @Transactional
    public PagoRegistradoResponse anularPago(UUID gimnasioId, UUID pagoId, AnularPagoRequest request, Usuario autor) {
        Fila antes = bloquear(gimnasioId);
        PagoSuscripcion pago = pagoDe(gimnasioId, pagoId);
        if (!pago.anulado()) {
            if (pago.reembolsado().signum() > 0) {
                throw new ConflictoException("Este pago tiene un reembolso. Si el pago nunca se hizo, anula primero el reembolso.");
            }
            String motivo = request.motivo().trim();
            suscripcionRepository.anularPago(gimnasioId, pagoId, motivo, autor, FechaNegocio.instante());
            recalcular(gimnasioId, antes, Boolean.TRUE.equals(request.confirmarSuspension()), autor, "PAGO_ANULADO",
                    describir(pago) + ". Motivo: " + motivo + ". ");
        }
        return respuesta(gimnasioId, pagoId);
    }

    /**
     * Anota lo que se le devolvió de un pago y, si se pide, le quita los meses que ya no tendrá. El pago
     * queda como estaba. Repetir la clave no lo anota dos veces.
     */
    @Transactional
    public PagoRegistradoResponse reembolsar(UUID gimnasioId, UUID pagoId, ReembolsoRequest request, Usuario autor) {
        Fila antes = bloquear(gimnasioId);
        ReembolsoGuardado repetido = suscripcionRepository.reembolsoPorClave(gimnasioId, request.clave()).orElse(null);
        if (repetido != null) {
            if (!mismoReembolso(repetido, pagoId, request)) {
                throw claveConOtrosDatos();
            }
            return respuesta(gimnasioId, pagoId);
        }
        PagoSuscripcion pago = pagoDe(gimnasioId, pagoId);
        LocalDate hoy = FechaNegocio.hoy();
        if (pago.anulado()) {
            throw new ConflictoException("Ese pago está anulado: no hay nada que devolver.");
        }
        if (request.fecha().isAfter(hoy) || request.fecha().isBefore(pago.fecha())) {
            throw new ReglaNegocioException("La fecha del reembolso va entre la del pago y hoy.");
        }
        BigDecimal queda = pago.monto().subtract(pago.reembolsado());
        if (request.monto().compareTo(queda) > 0) {
            throw new ReglaNegocioException(queda.signum() == 0 ? "Ese pago ya se devolvió completo."
                    : "De ese pago quedan " + dosDecimales(queda) + " " + pago.moneda() + " por devolver.");
        }
        int meses = pago.meses() - pago.mesesQuitados();
        if (request.meses() > meses) {
            throw new ReglaNegocioException(meses == 0 ? "A ese pago ya se le quitaron todos sus meses."
                    : "A ese pago le " + (meses == 1 ? "queda 1 mes" : "quedan " + meses + " meses") + " que quitar.");
        }
        suscripcionRepository.anotarReembolso(gimnasioId, pagoId, request, autor, FechaNegocio.instante());
        recalcular(gimnasioId, antes, Boolean.TRUE.equals(request.confirmarSuspension()), autor, "REEMBOLSO_REGISTRADO",
                "%s %s, %s, del pago del %s. ".formatted(dosDecimales(request.monto()), pago.moneda(), request.metodo(),
                        FECHA.format(pago.fecha()))
                        + (request.meses() == 0 ? "" : "Se le " + (request.meses() == 1 ? "quita 1 mes. " : "quitan " + request.meses() + " meses. "))
                        + "Motivo: " + request.motivo().trim() + ". ");
        return respuesta(gimnasioId, pagoId);
    }

    /** Para uno anotado por error: le devuelve los meses que le había quitado. Repetirlo no hace nada. */
    @Transactional
    public PagoRegistradoResponse anularReembolso(UUID gimnasioId, UUID pagoId, UUID reembolsoId, AnularPagoRequest request, Usuario autor) {
        Fila antes = bloquear(gimnasioId);
        Reembolso reembolso = pagoDe(gimnasioId, pagoId).reembolsos().stream()
                .filter(encontrado -> encontrado.id().equals(reembolsoId)).findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("Reembolso no encontrado"));
        if (!reembolso.anulado()) {
            String motivo = request.motivo().trim();
            suscripcionRepository.anularReembolso(gimnasioId, reembolsoId, motivo, autor, FechaNegocio.instante());
            recalcular(gimnasioId, antes, Boolean.TRUE.equals(request.confirmarSuspension()), autor, "REEMBOLSO_ANULADO",
                    dosDecimales(reembolso.monto()) + ", del " + FECHA.format(reembolso.fecha()) + ". Motivo: " + motivo + ". ");
        }
        return respuesta(gimnasioId, pagoId);
    }

    private PagoSuscripcion pagoDe(UUID gimnasioId, UUID pagoId) {
        return suscripcionRepository.pago(gimnasioId, pagoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Pago no encontrado"));
    }

    private PagoRegistradoResponse respuesta(UUID gimnasioId, UUID pagoId) {
        return new PagoRegistradoResponse(pagoDe(gimnasioId, pagoId), detalle(gimnasioId));
    }

    /** Lo que hace la plataforma con gimnasios.activo. */
    @Transactional
    public void anotarCambioManual(UUID gimnasioId, boolean activo, Usuario autor) {
        suscripcionRepository.anotarEvento(gimnasioId, activo ? "REACTIVADO_MANUAL" : "SUSPENDIDO_MANUAL", autor,
                FechaNegocio.instante(), null);
    }

    /** El siguiente que quiera cambiar algo de este gimnasio espera a que termine la transacción. */
    @Transactional
    public void bloquearParaCambiar(UUID gimnasioId) {
        bloquear(gimnasioId);
    }

    @Transactional
    public void anotarPlan(UUID gimnasioId, Usuario autor, String detalle) {
        suscripcionRepository.anotarEvento(gimnasioId, "PLAN_CAMBIADO", autor, FechaNegocio.instante(), detalle);
    }

    // --- Por dentro ---

    private Fila bloquear(UUID gimnasioId) {
        gimnasioRepository.bloquearPorId(gimnasioId)
                .filter(gimnasio -> !Boolean.TRUE.equals(gimnasio.getEsPlataforma()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Gimnasio no encontrado"));
        suscripcionRepository.asegurarFila(gimnasioId);
        return suscripcionRepository.buscar(gimnasioId);
    }

    /**
     * Un pago o unos días se suman al vencimiento, también en los días de margen: esos ya los usó. Si
     * estaba suspendido cuentan desde hoy, porque lo que pasó cerrado no se le cobra; y sin cobro no
     * hay un vencimiento al que sumarle.
     */
    private static LocalDate desdeCuando(Vigencia vigencia) {
        LocalDate hoy = FechaNegocio.hoy();
        return vigencia.venceEl() == null || ReglaSuscripcion.suspendido(vigencia.venceEl(), hoy) ? hoy : null;
    }

    /** Repasa los movimientos, guarda el vencimiento que sale y anota lo que pasó. */
    private void recalcular(UUID gimnasioId, Fila antes, boolean suspensionConfirmada, Usuario autor, String tipo, String detalle) {
        LocalDate hoy = FechaNegocio.hoy();
        Instant ahora = FechaNegocio.instante();
        Vigencia nueva = ReglaSuscripcion.calcular(suscripcionRepository.movimientos(gimnasioId));
        boolean estaba = ReglaSuscripcion.suspendido(antes.vigencia().venceEl(), hoy);
        boolean queda = ReglaSuscripcion.suspendido(nueva.venceEl(), hoy);
        if (queda && !estaba && !suspensionConfirmada) {
            throw new ConfirmarSuspensionException(tipo.equals("PAGO_ANULADO"));
        }
        if (!Objects.equals(nueva.venceEl(), antes.vigencia().venceEl()) || nueva.modalidad() != antes.vigencia().modalidad()) {
            // Si sigue suspendido, los días que ya llevaba siguen contando.
            Instant cambiadaEn = estaba && queda ? inicioSuspension(antes) : ahora;
            suscripcionRepository.guardarVigencia(gimnasioId, nueva, cambiadaEn);
        }
        if (estaba && !queda) {
            suscripcionRepository.anotarEvento(gimnasioId, "SUSPENDIDO_POR_PAGO", null,
                    inicioSuspension(antes), detalleSuspension(antes.vigencia()));
        }
        suscripcionRepository.anotarEvento(gimnasioId, tipo, autor, ahora,
                detalle + (nueva.equals(antes.vigencia()) ? "El vencimiento no cambia: " + describir(nueva)
                        : conMayuscula(describir(nueva)) + " (antes: " + describir(antes.vigencia()) + ")") + ".");
        if (estaba && !queda) {
            boolean sigueSuspendido = gimnasioRepository.findById(gimnasioId)
                    .map(gimnasio -> !Boolean.TRUE.equals(gimnasio.getActivo())).orElse(false);
            suscripcionRepository.anotarEvento(gimnasioId, "REACTIVADO_POR_PAGO", autor, ahora,
                    sigueSuspendido ? "Sigue suspendido por la plataforma." : null);
            // Como al reactivar uno suspendido a mano: las sesiones de antes no reviven.
            plataformaRepository.cerrarSesiones(gimnasioId);
        }
        log.info("Suscripción del gimnasio {}: {} por la cuenta de plataforma {}", gimnasioId, tipo, autor.getId());
    }

    private static Instant inicioSuspension(Fila fila) {
        return ReglaSuscripcion.inicioSuspension(fila.vigencia().venceEl(), fila.vigenciaCambiadaEn(), FechaNegocio.zona());
    }

    private static boolean mismoPago(PagoSuscripcion pago, PagoSuscripcionRequest request, String nota) {
        return pago.fecha().equals(request.fecha())
                && pago.monto().compareTo(request.monto()) == 0
                && pago.metodo().equals(request.metodo())
                && pago.meses() == request.meses()
                && Objects.equals(pago.nota(), nota);
    }

    private static boolean mismoReembolso(ReembolsoGuardado guardado, UUID pagoId, ReembolsoRequest request) {
        Reembolso reembolso = guardado.reembolso();
        return guardado.pagoId().equals(pagoId)
                && reembolso.fecha().equals(request.fecha())
                && reembolso.monto().compareTo(request.monto()) == 0
                && reembolso.metodo().equals(request.metodo())
                && reembolso.motivo().equals(request.motivo().trim())
                && reembolso.meses() == request.meses();
    }

    private static ConflictoException claveConOtrosDatos() {
        return new ConflictoException("Esta operación ya se guardó con otros datos. Actualiza la página y revisa antes de repetirla.");
    }

    private static BigDecimal total(BigDecimal base, List<Extra> extras) {
        return extras.stream().map(Extra::monto).reduce(dosDecimales(base), BigDecimal::add);
    }

    private static BigDecimal dosDecimales(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.UNNECESSARY);
    }

    private static String limpio(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }

    private static String describir(PagoSuscripcion pago) {
        return "%s %s, %s, %s, del %s".formatted(dosDecimales(pago.monto()), pago.moneda(), pago.metodo(),
                pago.meses() == 1 ? "1 mes" : pago.meses() + " meses", FECHA.format(pago.fecha()));
    }

    private static String describir(Descuento descuento, String moneda) {
        return "%s: %s menos al mes, %s".formatted(descuento.nombre(),
                descuento.tipo() == Tipo.PORCENTAJE ? descuento.valor().stripTrailingZeros().toPlainString() + " %"
                        : dosDecimales(descuento.valor()) + " " + moneda,
                descuento.hasta() == null ? "sin fecha de fin" : "hasta el " + FECHA.format(descuento.hasta()));
    }

    /** Para abrir una frase del historial. */
    private static String conMayuscula(String frase) {
        return Character.toUpperCase(frase.charAt(0)) + frase.substring(1);
    }

    private static String describir(Vigencia vigencia) {
        return switch (vigencia.modalidad()) {
            case SIN_COBRO -> "sin cobro";
            case PRUEBA -> "en prueba hasta el " + FECHA.format(vigencia.venceEl());
            case COBRO -> "pagado hasta el " + FECHA.format(vigencia.venceEl());
        };
    }

    private static String detalleSuspension(Vigencia vigencia) {
        return "Venció el " + FECHA.format(vigencia.venceEl()) + ".";
    }
}
