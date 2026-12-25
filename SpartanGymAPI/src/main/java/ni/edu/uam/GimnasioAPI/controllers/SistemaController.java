package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.services.IncidentesService;
import ni.edu.uam.GimnasioAPI.services.IncidentesService.SistemaResponse;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Cómo está el servidor: errores, correos que no salieron y último respaldo. Solo SUPERADMIN, por la ruta. */
@RestController
@RequestMapping("/api/plataforma/sistema")
@RequiredArgsConstructor
public class SistemaController {

    private final IncidentesService incidentes;

    @GetMapping
    public SistemaResponse sistema() {
        return incidentes.sistema();
    }

    @PostMapping("/incidentes/{id}/resolver")
    public SistemaResponse resolver(@PathVariable String id) {
        return incidentes.resolver(id);
    }

    @DeleteMapping("/correos-fallidos")
    public SistemaResponse quitarCorreosFallidos() {
        return incidentes.quitarCorreosFallidos();
    }
}
