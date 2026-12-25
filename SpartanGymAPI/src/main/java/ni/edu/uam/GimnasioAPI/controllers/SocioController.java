package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ActualizarSocioRequest;
import ni.edu.uam.GimnasioAPI.dto.ContactoSocioRequest;
import ni.edu.uam.GimnasioAPI.dto.EstadoSocioResponse;
import ni.edu.uam.GimnasioAPI.dto.FichaSocioResponse;
import ni.edu.uam.GimnasioAPI.dto.PlanSiguienteRequest;
import ni.edu.uam.GimnasioAPI.dto.PlanSiguienteResponse;
import ni.edu.uam.GimnasioAPI.dto.SocioCambioResponse;
import ni.edu.uam.GimnasioAPI.dto.SocioResponse;
import ni.edu.uam.GimnasioAPI.services.ConfirmacionCambioCorreo;
import ni.edu.uam.GimnasioAPI.services.CongelacionService;
import ni.edu.uam.GimnasioAPI.services.EdicionSocioService;
import ni.edu.uam.GimnasioAPI.services.FichaSocioService;
import ni.edu.uam.GimnasioAPI.services.PlanSiguienteService;
import ni.edu.uam.GimnasioAPI.services.SeguimientoSociosService;
import ni.edu.uam.GimnasioAPI.services.SocioService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/socios")
@RequiredArgsConstructor
public class SocioController {

    private final SocioService socioService;
    private final EdicionSocioService edicionSocioService;
    private final FichaSocioService fichaSocioService;
    private final PlanSiguienteService planSiguienteService;
    private final ConfirmacionCambioCorreo confirmacionCambioCorreo;
    private final CongelacionService congelacionService;
    private final SeguimientoSociosService seguimientoSociosService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA', 'ENTRENADOR')")
    public ResponseEntity<List<SocioResponse>> listar(Authentication auth) {
        return ResponseEntity.ok(socioService.listarSocios(auth));
    }

    // HU-08: recepción solo edita a los socios de su sucursal; administración, a todos.
    @PutMapping("/{socioId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA') "
            + "and @alcanceSucursal.puedeAtenderSocio(authentication, #socioId)")
    public ResponseEntity<SocioResponse> actualizar(@PathVariable UUID socioId,
                                                    @RequestBody ActualizarSocioRequest request,
                                                    Authentication auth) {
        return ResponseEntity.ok(edicionSocioService.actualizar(socioId, request, auth));
    }

    // HU-37: el socio cambia su propio correo, teléfono o dirección desde la app.
    @PutMapping("/me/contacto")
    @PreAuthorize("hasRole('SOCIO')")
    public ResponseEntity<SocioResponse> actualizarContactoPropio(@RequestBody ContactoSocioRequest request,
                                                                  Authentication auth) {
        confirmacionCambioCorreo.exigir(auth.getName(), request.email(), request.passwordActual());
        return ResponseEntity.ok(edicionSocioService.actualizarContactoPropio(request, auth));
    }

    @PutMapping("/me/plan-siguiente")
    @PreAuthorize("hasRole('SOCIO') and (#request.socioId == null "
            + "or @accesoSocio.esElMismo(authentication, #request.socioId))")
    public ResponseEntity<PlanSiguienteResponse> elegirPlanSiguiente(
            @RequestBody PlanSiguienteRequest request, Authentication auth) {
        return ResponseEntity.ok(planSiguienteService.elegir(auth.getName(), request.getTipoMembresiaId()));
    }

    @DeleteMapping("/me/plan-siguiente")
    @PreAuthorize("hasRole('SOCIO')")
    public ResponseEntity<PlanSiguienteResponse> cancelarPlanSiguiente(Authentication auth) {
        return ResponseEntity.ok(planSiguienteService.cancelar(auth.getName()));
    }

    // HU-07: datos, membresía y últimas asistencias. Recepción solo ve socios de su sucursal.
    @GetMapping("/{socioId}/ficha")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA') "
            + "and @alcanceSucursal.puedeAtenderSocio(authentication, #socioId)")
    public ResponseEntity<FichaSocioResponse> ficha(@PathVariable UUID socioId) {
        return ResponseEntity.ok(fichaSocioService.ficha(socioId));
    }

    @GetMapping("/seguimiento")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    public ResponseEntity<SeguimientoSociosService.Seguimiento> seguimiento(Authentication auth) {
        return ResponseEntity.ok(seguimientoSociosService.consultar(auth));
    }

    public record CongelarRequest(java.time.LocalDate hasta, String motivo) {}

    @PostMapping("/{socioId}/congelar")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA') "
            + "and @alcanceSucursal.puedeAtenderSocio(authentication, #socioId)")
    public ResponseEntity<FichaSocioResponse> congelar(@PathVariable UUID socioId, @RequestBody CongelarRequest request) {
        congelacionService.congelar(socioId, request.hasta(), request.motivo());
        return ResponseEntity.ok(fichaSocioService.ficha(socioId));
    }

    @PostMapping("/{socioId}/reanudar")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA') "
            + "and @alcanceSucursal.puedeAtenderSocio(authentication, #socioId)")
    public ResponseEntity<FichaSocioResponse> reanudar(@PathVariable UUID socioId) {
        congelacionService.reanudar(socioId);
        return ResponseEntity.ok(fichaSocioService.ficha(socioId));
    }

    @GetMapping("/{socioId}/cambios")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA') "
            + "and @alcanceSucursal.puedeAtenderSocio(authentication, #socioId)")
    public ResponseEntity<List<SocioCambioResponse>> cambios(@PathVariable UUID socioId) {
        return ResponseEntity.ok(edicionSocioService.historial(socioId));
    }

    // Mismo criterio que el resto de endpoints con socioId: el personal ve a cualquier socio,
    // un socio solo se ve a si mismo.
    @GetMapping("/estado/{socioId}")
    @PreAuthorize("(hasAnyRole('ADMIN', 'RECEPCIONISTA', 'ENTRENADOR') "
            + "and @alcanceSucursal.puedeAtenderSocio(authentication, #socioId)) "
            + "or @accesoSocio.esElMismo(authentication, #socioId)")
    public ResponseEntity<EstadoSocioResponse> consultarEstado(@PathVariable UUID socioId) {
        return ResponseEntity.ok(socioService.consultarEstado(socioId));
    }
}
