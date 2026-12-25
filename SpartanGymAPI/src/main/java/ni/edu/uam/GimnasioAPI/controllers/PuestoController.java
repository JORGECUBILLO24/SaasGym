package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PuestoDtos.MisPermisos;
import ni.edu.uam.GimnasioAPI.dto.PuestoDtos.PuestoRequest;
import ni.edu.uam.GimnasioAPI.dto.PuestoDtos.PuestoResponse;
import ni.edu.uam.GimnasioAPI.dto.PuestoDtos.Puestos;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import ni.edu.uam.GimnasioAPI.services.PuestoService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/puestos")
@RequiredArgsConstructor
public class PuestoController {

    private final PuestoService puestos;

    /** Para que cada panel muestre solo lo que la persona puede hacer. */
    @GetMapping("/mio")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA', 'ENTRENADOR')")
    public MisPermisos mio(@AuthenticationPrincipal UserDetailsImpl quien) {
        return puestos.mios(quien.getUsuario().getId());
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    public Puestos listar() {
        return puestos.listar();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ADMIN')")
    public PuestoResponse crear(@RequestBody PuestoRequest datos) {
        return puestos.crear(datos);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public PuestoResponse cambiar(@PathVariable UUID id, @RequestBody PuestoRequest datos) {
        return puestos.cambiar(id, datos);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public void quitar(@PathVariable UUID id) {
        puestos.quitar(id);
    }
}
