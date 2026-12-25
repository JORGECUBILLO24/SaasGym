package ni.edu.uam.GimnasioAPI.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.AjustesRequest;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.AjustesResponse;
import ni.edu.uam.GimnasioAPI.dto.ProductoDtos.ProductoResponse;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import ni.edu.uam.GimnasioAPI.services.ProductoService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/** {@code /api/producto} es pública y no pide gimnasio; {@code /api/plataforma/producto} es solo de SUPERADMIN. */
@RestController
@RequiredArgsConstructor
public class ProductoController {

    private final ProductoService productoService;

    @GetMapping("/api/producto")
    public ResponseEntity<ProductoResponse> publico() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(1)).cachePublic()).body(productoService.publico());
    }

    @GetMapping("/api/plataforma/producto")
    public AjustesResponse ajustes() {
        return productoService.ajustes();
    }

    @PutMapping("/api/plataforma/producto")
    public AjustesResponse guardar(@Valid @RequestBody AjustesRequest request, @AuthenticationPrincipal UserDetailsImpl sesion) {
        return productoService.guardar(request, sesion.getUsuario());
    }
}
