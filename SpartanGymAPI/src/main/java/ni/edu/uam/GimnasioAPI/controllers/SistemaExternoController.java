package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.services.SistemaExternoService;
import ni.edu.uam.GimnasioAPI.services.SistemaExternoService.Pagina;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

/** Lo que otro sistema del gimnasio puede leer. Entra con su clave y no cambia nada. Ver docs/INTEGRACIONES.md. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class SistemaExternoController {

    private final SistemaExternoService datos;

    @GetMapping("/socios")
    public Pagina socios(@RequestParam(defaultValue = "1") int pagina) {
        return datos.socios(pagina);
    }

    @GetMapping("/cobros")
    public Pagina cobros(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                         @RequestParam(defaultValue = "1") int pagina) {
        return datos.cobros(desde, hasta, pagina);
    }

    @GetMapping("/entradas")
    public Pagina entradas(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                           @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
                           @RequestParam(defaultValue = "1") int pagina) {
        return datos.entradas(desde, hasta, pagina);
    }
}
