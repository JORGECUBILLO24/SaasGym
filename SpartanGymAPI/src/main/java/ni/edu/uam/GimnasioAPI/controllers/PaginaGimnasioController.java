package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto;
import ni.edu.uam.GimnasioAPI.services.PaginaGimnasioService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** El administrador edita la página pública de su gimnasio: el de su sesión, diga lo que diga el slug. */
@RestController
@RequestMapping("/api/pagina-gimnasio")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class PaginaGimnasioController {

    private final PaginaGimnasioService service;

    @GetMapping
    public ResponseEntity<PaginaGimnasioDto.Editable> obtener() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.obtener());
    }

    @PutMapping
    public ResponseEntity<Void> publicar(@RequestBody PaginaGimnasioDto.Pagina pagina) {
        service.publicar(pagina);
        return ResponseEntity.noContent().build();
    }
}
