package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.EstadoObjetivoResponse;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.ObjetivoFisicoRequest;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.ObjetivoFisicoResponse;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.ObjetivoSocioEntrenadorResponse;
import ni.edu.uam.GimnasioAPI.services.ObjetivoFisicoService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Objetivo físico. El socio registra el suyo; el entrenador de su sucursal ve los datos
 * (nunca la foto, que no se guarda) para armarle la rutina. Nadie más los ve.
 */
@RestController
@RequiredArgsConstructor
public class ObjetivoFisicoController {

    private final ObjetivoFisicoService objetivoService;

    @GetMapping("/api/objetivo-fisico")
    @PreAuthorize("hasAuthority('ROLE_SOCIO')")
    public ResponseEntity<EstadoObjetivoResponse> estado(Authentication auth) {
        return privado(objetivoService.estado(auth));
    }

    @GetMapping("/api/objetivo-fisico/historial")
    @PreAuthorize("hasAuthority('ROLE_SOCIO')")
    public ResponseEntity<List<ObjetivoFisicoResponse>> historial(Authentication auth) {
        return privado(objetivoService.historial(auth));
    }

    @PostMapping("/api/objetivo-fisico")
    @PreAuthorize("hasAuthority('ROLE_SOCIO')")
    public ResponseEntity<ObjetivoFisicoResponse> registrar(@RequestBody ObjetivoFisicoRequest request, Authentication auth) {
        return privado(objetivoService.registrar(request, auth));
    }

    @GetMapping("/api/entrenador/socios/{socioId}/objetivo-fisico")
    @PreAuthorize("hasAuthority('ROLE_ENTRENADOR') and @alcanceSucursal.puedeAtenderSocio(authentication, #socioId)")
    public ResponseEntity<ObjetivoSocioEntrenadorResponse> deSocio(@PathVariable UUID socioId) {
        return privado(objetivoService.paraEntrenador(socioId));
    }

    private static <T> ResponseEntity<T> privado(T cuerpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cuerpo);
    }
}
