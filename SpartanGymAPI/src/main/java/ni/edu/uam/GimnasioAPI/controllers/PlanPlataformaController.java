package ni.edu.uam.GimnasioAPI.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.AsignarPlanRequest;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.MiPlanResponse;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.ModulosResponse;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.PlanDelGimnasio;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.PlanRequest;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.PlanResponse;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import ni.edu.uam.GimnasioAPI.services.PlanPlataformaService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Lo de {@code /api/plataforma} es solo de SUPERADMIN: lo exige SecurityConfig para toda la ruta. */
@RestController
@RequiredArgsConstructor
public class PlanPlataformaController {

    private final PlanPlataformaService planPlataformaService;

    @GetMapping("/api/plataforma/planes")
    public List<PlanResponse> listar() {
        return planPlataformaService.listar();
    }

    @PostMapping("/api/plataforma/planes")
    @ResponseStatus(HttpStatus.CREATED)
    public PlanResponse crear(@Valid @RequestBody PlanRequest request) {
        return planPlataformaService.crear(request);
    }

    @PutMapping("/api/plataforma/planes/{id}")
    public PlanResponse actualizar(@PathVariable UUID id, @Valid @RequestBody PlanRequest request,
                                   @AuthenticationPrincipal UserDetailsImpl sesion) {
        return planPlataformaService.actualizar(id, request, sesion.getUsuario());
    }

    @DeleteMapping("/api/plataforma/planes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable UUID id) {
        planPlataformaService.eliminar(id);
    }

    @PutMapping("/api/plataforma/gimnasios/{id}/suscripcion/plan")
    public PlanDelGimnasio asignar(@PathVariable UUID id, @Valid @RequestBody AsignarPlanRequest request,
                                   @AuthenticationPrincipal UserDetailsImpl sesion) {
        return planPlataformaService.asignar(id, request, sesion.getUsuario());
    }

    /** Lo que el dueño tiene contratado y cuánto lleva usado. */
    @GetMapping("/api/suscripcion/plan")
    @PreAuthorize("hasRole('ADMIN')")
    public MiPlanResponse miPlan() {
        return planPlataformaService.miPlan(TenantContext.requireTenantId());
    }

    /** Para que cada panel muestre solo lo que el gimnasio tiene. */
    @GetMapping("/api/suscripcion/modulos")
    public ModulosResponse modulos() {
        return new ModulosResponse(planPlataformaService.modulos(TenantContext.requireTenantId()));
    }
}
