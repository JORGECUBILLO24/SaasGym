package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.CajaDtos.CajaAbierta;
import ni.edu.uam.GimnasioAPI.dto.CajaDtos.CerrarCajaRequest;
import ni.edu.uam.GimnasioAPI.dto.CajaDtos.CierreCaja;
import ni.edu.uam.GimnasioAPI.services.CajaService;
import ni.edu.uam.GimnasioAPI.services.EnviosUnicos;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** La caja de cada sucursal. Recepción solo ve y cierra la suya. */
@RestController
@RequestMapping("/api/caja")
@PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
@RequiredArgsConstructor
public class CajaController {

    private final CajaService cajaService;
    private final EnviosUnicos enviosUnicos;

    @GetMapping
    public CajaAbierta abierta(@RequestParam(required = false) UUID sucursalId, Authentication auth) {
        return cajaService.abierta(sucursalId, auth);
    }

    @GetMapping("/cierres")
    public List<CierreCaja> cierres(@RequestParam(required = false) UUID sucursalId, Authentication auth) {
        return cajaService.cierres(sucursalId, auth);
    }

    @GetMapping("/cierres/{id}")
    public CierreCaja cierre(@PathVariable UUID id, Authentication auth) {
        return cajaService.cierre(id, auth);
    }

    @PostMapping("/cierres")
    public ResponseEntity<Object> cerrar(@RequestBody CerrarCajaRequest request, Authentication auth) {
        return enviosUnicos.unaVez(request, () -> cajaService.cerrar(request, auth));
    }
}
