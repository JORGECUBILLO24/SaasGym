package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SincronizarRequest;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SincronizarResponse;
import ni.edu.uam.GimnasioAPI.services.SincronizacionEntrenamientoService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Registro de entrenamiento del socio. Cada socio ve y registra solo lo suyo (el socio sale de
 * la sesión) y las respuestas no se guardan en cachés.
 */
@RestController
@RequestMapping("/api/entrenamientos")
@PreAuthorize("hasAuthority('ROLE_SOCIO')")
@RequiredArgsConstructor
public class EntrenamientoController {

    private final SincronizacionEntrenamientoService sincronizacionService;

    /** Crea, corrige y borra series. Se puede reintentar: el mismo envío no duplica nada. */
    @PostMapping("/sincronizar")
    public ResponseEntity<SincronizarResponse> sincronizar(@RequestBody SincronizarRequest request, Authentication auth) {
        return privado(sincronizacionService.sincronizar(request, auth));
    }

    private static <T> ResponseEntity<T> privado(T cuerpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cuerpo);
    }
}
