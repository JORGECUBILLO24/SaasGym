package ni.edu.uam.GimnasioAPI.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.AnularPagoRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.AvisoSuscripcionResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.DiasRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.PagoRegistradoResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.PagoSuscripcionRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.PrecioRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.ReembolsoRequest;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.SuscripcionDetalle;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.VigenciaRequest;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import ni.edu.uam.GimnasioAPI.services.SuscripcionService;
import ni.edu.uam.GimnasioAPI.services.SuscripcionService.ResultadoPago;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Precio, vigencia y pagos de un gimnasio. Lo de {@code /api/plataforma} es solo de SUPERADMIN: lo
 * exige SecurityConfig para toda la ruta. El aviso es lo único que ve el dueño.
 */
@RestController
@RequiredArgsConstructor
public class SuscripcionController {

    private static final String RUTA = "/api/plataforma/gimnasios/{id}/suscripcion";

    private final SuscripcionService suscripcionService;

    @PutMapping(RUTA + "/precio")
    public SuscripcionDetalle cambiarPrecio(@PathVariable UUID id, @Valid @RequestBody PrecioRequest request,
                                            @AuthenticationPrincipal UserDetailsImpl sesion) {
        return suscripcionService.cambiarPrecio(id, request, sesion.getUsuario());
    }

    @PutMapping(RUTA + "/vigencia")
    public SuscripcionDetalle cambiarVigencia(@PathVariable UUID id, @Valid @RequestBody VigenciaRequest request,
                                              @AuthenticationPrincipal UserDetailsImpl sesion) {
        return suscripcionService.cambiarVigencia(id, request, sesion.getUsuario());
    }

    @PostMapping(RUTA + "/dias")
    public SuscripcionDetalle darDias(@PathVariable UUID id, @Valid @RequestBody DiasRequest request,
                                      @AuthenticationPrincipal UserDetailsImpl sesion) {
        return suscripcionService.darDias(id, request, sesion.getUsuario());
    }

    /** 201 si lo creó; 200 con el mismo pago si la clave ya se había usado. */
    @PostMapping(RUTA + "/pagos")
    public ResponseEntity<PagoRegistradoResponse> registrarPago(@PathVariable UUID id,
                                                                @Valid @RequestBody PagoSuscripcionRequest request,
                                                                @AuthenticationPrincipal UserDetailsImpl sesion) {
        ResultadoPago resultado = suscripcionService.registrarPago(id, request, sesion.getUsuario());
        return ResponseEntity.status(resultado.nuevo() ? HttpStatus.CREATED : HttpStatus.OK).body(resultado.respuesta());
    }

    @PostMapping(RUTA + "/pagos/{pagoId}/anular")
    public PagoRegistradoResponse anularPago(@PathVariable UUID id, @PathVariable UUID pagoId,
                                             @Valid @RequestBody AnularPagoRequest request,
                                             @AuthenticationPrincipal UserDetailsImpl sesion) {
        return suscripcionService.anularPago(id, pagoId, request, sesion.getUsuario());
    }

    /** Lo que se devolvió de un pago. Repetir la clave devuelve lo mismo sin anotarlo otra vez. */
    @PostMapping(RUTA + "/pagos/{pagoId}/reembolsos")
    public PagoRegistradoResponse reembolsar(@PathVariable UUID id, @PathVariable UUID pagoId,
                                             @Valid @RequestBody ReembolsoRequest request,
                                             @AuthenticationPrincipal UserDetailsImpl sesion) {
        return suscripcionService.reembolsar(id, pagoId, request, sesion.getUsuario());
    }

    @PostMapping(RUTA + "/pagos/{pagoId}/reembolsos/{reembolsoId}/anular")
    public PagoRegistradoResponse anularReembolso(@PathVariable UUID id, @PathVariable UUID pagoId, @PathVariable UUID reembolsoId,
                                                  @Valid @RequestBody AnularPagoRequest request,
                                                  @AuthenticationPrincipal UserDetailsImpl sesion) {
        return suscripcionService.anularReembolso(id, pagoId, reembolsoId, request, sesion.getUsuario());
    }

    /** Para el aviso del panel del dueño: el gimnasio sale de su sesión. */
    @GetMapping("/api/suscripcion/aviso")
    @PreAuthorize("hasRole('ADMIN')")
    public AvisoSuscripcionResponse aviso() {
        return suscripcionService.aviso(TenantContext.requireTenantId());
    }
}
