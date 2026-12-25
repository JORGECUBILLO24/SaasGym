package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ClaveDtos.ClaveRequest;
import ni.edu.uam.GimnasioAPI.dto.ClaveDtos.ClaveResponse;
import ni.edu.uam.GimnasioAPI.services.ClaveAccesoService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

/** Las claves de las puertas y de los otros sistemas del gimnasio. */
@RestController
@RequestMapping("/api/claves")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class ClaveAccesoController {

    private final ClaveAccesoService claves;

    @GetMapping
    public List<ClaveResponse> listar() {
        return claves.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ClaveResponse crear(@RequestBody ClaveRequest datos) {
        return claves.crear(datos);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitar(@PathVariable UUID id) {
        claves.quitar(id);
    }
}
