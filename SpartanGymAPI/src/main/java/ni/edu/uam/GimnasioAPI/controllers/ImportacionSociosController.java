package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ImportacionDtos.Importacion;
import ni.edu.uam.GimnasioAPI.dto.ImportacionDtos.ImportarRequest;
import ni.edu.uam.GimnasioAPI.dto.ImportacionDtos.Revision;
import ni.edu.uam.GimnasioAPI.services.EnviosUnicos;
import ni.edu.uam.GimnasioAPI.services.ImportacionSociosService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Pasar los socios de un archivo al sistema (#114). Solo administración. */
@RestController
@RequestMapping("/api/socios/importaciones")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class ImportacionSociosController {

    private final ImportacionSociosService importacion;
    private final EnviosUnicos enviosUnicos;

    @GetMapping
    public List<Importacion> listar() {
        return importacion.listar();
    }

    /** Dice qué pasaría, sin guardar nada. */
    @PostMapping("/revisar")
    public Revision revisar(@RequestBody ImportarRequest pedido) {
        return importacion.revisar(pedido);
    }

    @PostMapping
    public ResponseEntity<Object> importar(@RequestBody ImportarRequest pedido) {
        return enviosUnicos.unaVez(pedido, () -> importacion.importar(pedido));
    }

    @PostMapping("/{id}/deshacer")
    public Importacion deshacer(@PathVariable UUID id) {
        return importacion.deshacer(id);
    }

    @PostMapping("/{id}/invitar")
    public Importacion invitar(@PathVariable UUID id) {
        return importacion.invitar(id);
    }
}
