package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.GimnasioPublicoResponse;
import ni.edu.uam.GimnasioAPI.services.GimnasioPublicoService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Público y de solo lectura: el gimnasio se elige con el slug del encabezado, como en /api/configuracion. */
@RestController
@RequestMapping("/api/gimnasio-publico")
@RequiredArgsConstructor
public class GimnasioPublicoController {

    private final GimnasioPublicoService service;

    @GetMapping
    public ResponseEntity<GimnasioPublicoResponse> obtener() {
        // Dice si está abierto ahora mismo: una copia guardada mentiría.
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.obtener());
    }

    /** Aparte porque pesan: la página enseña el texto mientras llegan. */
    @GetMapping("/fotos")
    public ResponseEntity<GimnasioPublicoResponse.Fotos> fotos() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.fotos());
    }
}
