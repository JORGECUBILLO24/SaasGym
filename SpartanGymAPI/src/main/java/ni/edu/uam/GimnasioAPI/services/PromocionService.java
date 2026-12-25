package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PromocionDtos.DescuentoRequest;
import ni.edu.uam.GimnasioAPI.dto.PromocionDtos.PromocionRequest;
import ni.edu.uam.GimnasioAPI.dto.PromocionDtos.PromocionResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.SuscripcionDetalle;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.PlanPlataformaRepository;
import ni.edu.uam.GimnasioAPI.repositories.PromocionRepository;
import ni.edu.uam.GimnasioAPI.util.Descuento.Tipo;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Las promociones que se ofrecen y el descuento que tiene cada cliente. */
@Service
@RequiredArgsConstructor
public class PromocionService {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private final PromocionRepository promociones;
    private final PlanPlataformaRepository planes;
    private final SuscripcionService suscripcionService;

    @Transactional(readOnly = true)
    public List<PromocionResponse> listar() {
        return promociones.listar(FechaNegocio.hoy());
    }

    @Transactional
    public PromocionResponse crear(PromocionRequest request) {
        validar(request);
        return buscar(conNombreLibre(() -> promociones.crear(request)));
    }

    /** Lo nuevo vale para quien la reciba desde ahora; quien ya la tiene conserva su descuento. */
    @Transactional
    public PromocionResponse actualizar(UUID id, PromocionRequest request) {
        buscar(id);
        validar(request);
        conNombreLibre(() -> {
            promociones.actualizar(id, request);
            return id;
        });
        return buscar(id);
    }

    @Transactional
    public void eliminar(UUID id) {
        buscar(id);
        promociones.eliminar(id);
    }

    /** Pone o cambia el descuento de un cliente. */
    @Transactional
    public SuscripcionDetalle aplicar(UUID gimnasioId, DescuentoRequest request, Usuario autor) {
        if (request.promocionId() == null) {
            if (request.nombre() == null || request.nombre().isBlank() || request.tipo() == null || request.valor() == null) {
                throw new ReglaNegocioException("Elige una promoción, o escribe el nombre y cuánto descuenta.");
            }
            validarValor(request.tipo(), request.valor());
            return suscripcionService.ponerDescuento(gimnasioId, null, request.nombre().trim(), request.tipo(), request.valor(),
                    request.meses(), autor);
        }
        PromocionResponse promocion = buscar(request.promocionId());
        if (!promocion.seOfrece(FechaNegocio.hoy())) {
            throw new ReglaNegocioException("Esa promoción no se ofrece hoy. Para dársela igual, ponle un descuento especial.");
        }
        suscripcionService.bloquearParaCambiar(gimnasioId);
        if (promocion.planId() != null
                && !promocion.planId().equals(planes.delGimnasio(gimnasioId, FechaNegocio.hoy()).id())) {
            throw new ReglaNegocioException("Esa promoción es solo para el plan " + promocion.plan() + ".");
        }
        if (promocion.moneda() != null && !promocion.moneda().equals(suscripcionService.detalle(gimnasioId).monedaCobro())) {
            throw new ReglaNegocioException("Esa promoción está en otra moneda que la de su cobro.");
        }
        return suscripcionService.ponerDescuento(gimnasioId, promocion.id(), promocion.nombre(), promocion.tipo(), promocion.valor(),
                promocion.meses(), autor);
    }

    // --- Por dentro ---

    private PromocionResponse buscar(UUID id) {
        return promociones.buscar(id, FechaNegocio.hoy()).orElseThrow(() -> new RecursoNoEncontradoException("Promoción no encontrada"));
    }

    private void validar(PromocionRequest request) {
        validarValor(request.tipo(), request.valor());
        if ((request.tipo() == Tipo.MONTO) != (request.moneda() != null)) {
            throw new ReglaNegocioException(request.tipo() == Tipo.MONTO ? "Indica en qué moneda es el descuento."
                    : "Un porcentaje no lleva moneda.");
        }
        LocalDate empieza = request.empiezaEl();
        if (empieza != null && request.terminaEl() != null && request.terminaEl().isBefore(empieza)) {
            throw new ReglaNegocioException("La promoción no puede terminar antes de empezar.");
        }
        if (request.planId() != null) {
            String moneda = planes.buscar(request.planId())
                    .orElseThrow(() -> new RecursoNoEncontradoException("Plan no encontrado")).moneda();
            if (request.moneda() != null && !request.moneda().equals(moneda)) {
                throw new ReglaNegocioException("El descuento y el plan están en monedas distintas.");
            }
        }
    }

    private static void validarValor(Tipo tipo, BigDecimal valor) {
        if (tipo == Tipo.PORCENTAJE && valor.compareTo(CIEN) > 0) {
            throw new ReglaNegocioException("El porcentaje no puede pasar de 100.");
        }
    }

    private static UUID conNombreLibre(Supplier<UUID> guardar) {
        try {
            return guardar.get();
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("ux_promociones_plataforma_nombre")) {
                throw new ConflictoException("Ya hay una promoción con ese nombre.");
            }
            throw e;
        }
    }
}
