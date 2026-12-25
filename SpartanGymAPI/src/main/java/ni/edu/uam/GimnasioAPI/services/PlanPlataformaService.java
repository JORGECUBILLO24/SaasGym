package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.AsignarPlanRequest;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.MiPlanResponse;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.PlanDelGimnasio;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.PlanRequest;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.PlanResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.PrecioRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.SuscripcionDetalle;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.PlanPlataformaRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ModuloPlan;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/** Los planes que vende la plataforma y cuál tiene cada gimnasio. */
@Service
@RequiredArgsConstructor
public class PlanPlataformaService {

    private final PlanPlataformaRepository planes;
    private final SuscripcionService suscripcionService;

    @Transactional(readOnly = true)
    public List<PlanResponse> listar() {
        return planes.listar();
    }

    @Transactional
    public PlanResponse crear(PlanRequest request) {
        return buscar(conNombreLibre(() -> planes.crear(request)));
    }

    /**
     * Los límites y las partes valen al momento para quienes ya tienen el plan. El precio no: solo cambia el
     * de ellos si se pide, y nunca el de quien tiene uno especial.
     */
    @Transactional
    public PlanResponse actualizar(UUID id, PlanRequest request, Usuario autor) {
        planes.bloquear(id);
        PlanResponse antes = buscar(id);
        conNombreLibre(() -> {
            planes.actualizar(id, request);
            return id;
        });
        boolean cambiaPrecio = antes.precio().compareTo(request.precio()) != 0 || !antes.moneda().equals(request.moneda());
        if (cambiaPrecio && Boolean.TRUE.equals(request.aplicarPrecio())) {
            planes.gimnasiosConPrecio(id, antes.precio(), antes.moneda())
                    .forEach(gimnasio -> ponerPrecio(gimnasio, request.precio(), request.moneda(), autor));
        }
        return buscar(id);
    }

    @Transactional
    public void eliminar(UUID id) {
        planes.bloquear(id);
        if (buscar(id).gimnasios() > 0) {
            throw new ConflictoException("Hay gimnasios con este plan. Deja de ofrecerlo, o cámbiales el plan primero.");
        }
        planes.eliminar(id);
    }

    @Transactional
    public PlanDelGimnasio asignar(UUID gimnasioId, AsignarPlanRequest request, Usuario autor) {
        AsignarPlanRequest datos = request.planId() != null ? request
                : AsignarPlanRequest.sinAdicionales(null, false);
        PlanResponse plan = null;
        if (datos.planId() != null) {
            planes.bloquear(datos.planId());
            plan = buscar(datos.planId());
        }
        suscripcionService.bloquearParaCambiar(gimnasioId);
        PlanDelGimnasio antes = delGimnasio(gimnasioId);
        if (plan != null && !plan.activo() && !plan.id().equals(antes.id())) {
            throw new ReglaNegocioException("Ese plan ya no se ofrece.");
        }
        planes.asignar(gimnasioId, datos);
        PlanDelGimnasio despues = delGimnasio(gimnasioId);
        if (!describir(antes).equals(describir(despues))) {
            suscripcionService.anotarPlan(gimnasioId, autor, "De " + describir(antes) + " a " + describir(despues) + ".");
        }
        if (plan != null && datos.usarPrecioDelPlan()) {
            ponerPrecio(gimnasioId, plan.precio(), plan.moneda(), autor);
        }
        return despues;
    }

    @Transactional(readOnly = true)
    public PlanDelGimnasio delGimnasio(UUID gimnasioId) {
        return planes.delGimnasio(gimnasioId, FechaNegocio.hoy());
    }

    @Transactional(readOnly = true)
    public List<ModuloPlan> modulos(UUID gimnasioId) {
        return planes.modulos(gimnasioId);
    }

    @Transactional(readOnly = true)
    public MiPlanResponse miPlan(UUID gimnasioId) {
        SuscripcionDetalle suscripcion = suscripcionService.detalle(gimnasioId);
        return new MiPlanResponse(delGimnasio(gimnasioId), suscripcion.estado(), suscripcion.enPrueba(),
                suscripcion.proximoCobro(), suscripcion.diasRestantes());
    }

    // --- Por dentro ---

    private PlanResponse buscar(UUID id) {
        return planes.buscar(id).orElseThrow(() -> new RecursoNoEncontradoException("Plan no encontrado"));
    }

    /** Los extras cobrados aparte se conservan. */
    private void ponerPrecio(UUID gimnasioId, BigDecimal precio, String moneda, Usuario autor) {
        suscripcionService.cambiarPrecio(gimnasioId,
                new PrecioRequest(precio, moneda, suscripcionService.detalle(gimnasioId).extras()), autor);
    }

    private static UUID conNombreLibre(Supplier<UUID> guardar) {
        try {
            return guardar.get();
        } catch (DataIntegrityViolationException e) {
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("ux_planes_plataforma_nombre")) {
                throw new ConflictoException("Ya hay un plan con ese nombre.");
            }
            throw e;
        }
    }

    private static String describir(PlanDelGimnasio plan) {
        if (plan.id() == null) {
            return "sin plan";
        }
        return plan.nombre() + " (" + tope(plan.sucursales().maximo(), "sucursal", "sucursales") + ", "
                + tope(plan.personal().maximo(), "de personal", "de personal") + ", "
                + tope(plan.socios().maximo(), "socio", "socios") + ", " + plan.modulos().size() + " partes)";
    }

    private static String tope(Integer maximo, String uno, String varios) {
        return maximo == null ? varios + " sin límite" : maximo + " " + (maximo == 1 ? uno : varios);
    }
}
