package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.AsistenciaQrRequest;
import ni.edu.uam.GimnasioAPI.services.AsistenciaService;
import ni.edu.uam.GimnasioAPI.services.AsistenciaService.EntradaPorPuerta;
import ni.edu.uam.GimnasioAPI.services.ClaveAccesoService.Clave;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Lo que usa un torniquete o una puerta. Entra con su clave (ClaveAccesoFilter). Ver docs/PUERTAS.md. */
@RestController
@RequestMapping("/api/puerta")
@RequiredArgsConstructor
public class PuertaController {

    private final AsistenciaService asistencias;

    /** Para comprobar la clave al instalarla y para que el panel muestre que sigue conectada. */
    @GetMapping("/estado")
    public Map<String, String> estado(@AuthenticationPrincipal Clave puerta) {
        return Map.of("puerta", puerta.nombre());
    }

    @PostMapping("/entrada")
    public EntradaPorPuerta entrada(@AuthenticationPrincipal Clave puerta, @RequestBody AsistenciaQrRequest request) {
        return asistencias.entrarPorPuerta(request.getToken(), puerta.todasLasSucursales() ? null : puerta.sucursalId());
    }
}
