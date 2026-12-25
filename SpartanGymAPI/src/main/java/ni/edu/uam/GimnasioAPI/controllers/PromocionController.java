package ni.edu.uam.GimnasioAPI.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PromocionDtos.DescuentoRequest;
import ni.edu.uam.GimnasioAPI.dto.PromocionDtos.PromocionRequest;
import ni.edu.uam.GimnasioAPI.dto.PromocionDtos.PromocionResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.SuscripcionDetalle;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import ni.edu.uam.GimnasioAPI.services.PromocionService;
import ni.edu.uam.GimnasioAPI.services.SuscripcionService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Solo SUPERADMIN: lo exige SecurityConfig para toda la ruta. */
@RestController
@RequestMapping("/api/plataforma")
@RequiredArgsConstructor
public class PromocionController {

    private static final String DESCUENTO = "/gimnasios/{id}/suscripcion/descuento";

    private final PromocionService promocionService;
    private final SuscripcionService suscripcionService;

    @GetMapping("/promociones")
    public List<PromocionResponse> listar() {
        return promocionService.listar();
    }

    @PostMapping("/promociones")
    @ResponseStatus(HttpStatus.CREATED)
    public PromocionResponse crear(@Valid @RequestBody PromocionRequest request) {
        return promocionService.crear(request);
    }

    @PutMapping("/promociones/{id}")
    public PromocionResponse actualizar(@PathVariable UUID id, @Valid @RequestBody PromocionRequest request) {
        return promocionService.actualizar(id, request);
    }

    @DeleteMapping("/promociones/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable UUID id) {
        promocionService.eliminar(id);
    }

    @PutMapping(DESCUENTO)
    public SuscripcionDetalle aplicar(@PathVariable UUID id, @Valid @RequestBody DescuentoRequest request,
                                      @AuthenticationPrincipal UserDetailsImpl sesion) {
        return promocionService.aplicar(id, request, sesion.getUsuario());
    }

    @DeleteMapping(DESCUENTO)
    public SuscripcionDetalle quitar(@PathVariable UUID id, @AuthenticationPrincipal UserDetailsImpl sesion) {
        return suscripcionService.quitarDescuento(id, sesion.getUsuario());
    }
}
