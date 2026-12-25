package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.AsistenciaClaseRequest;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.ClaseRequest;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.ClaseResponse;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.Reserva;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.ReservaRequest;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.Sesion;
import ni.edu.uam.GimnasioAPI.services.ClaseService;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Clases con cupo. Administración las crea; el socio aparta su lugar y el personal ve quién viene. */
@RestController
@RequestMapping("/api/clases")
@RequiredArgsConstructor
public class ClaseController {

    private static final String PERSONAL = "hasAnyRole('ADMIN', 'RECEPCIONISTA', 'ENTRENADOR')";

    private final ClaseService claseService;

    /** Las de hoy y los seis días que siguen. */
    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public List<Sesion> semana(Authentication auth) {
        return claseService.semana(auth);
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ClaseResponse crear(@RequestBody ClaseRequest pedido) {
        return claseService.crear(pedido);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ClaseResponse cambiar(@PathVariable UUID id, @RequestBody ClaseRequest pedido) {
        return claseService.cambiar(id, pedido);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void quitar(@PathVariable UUID id) {
        claseService.quitar(id);
    }

    @GetMapping("/{id}/reservas")
    @PreAuthorize(PERSONAL)
    public List<Reserva> reservas(@PathVariable UUID id, @RequestParam LocalDate fecha, Authentication auth) {
        return claseService.reservas(id, fecha, auth);
    }

    @PostMapping("/{id}/reservas")
    @PreAuthorize("isAuthenticated()")
    public Reserva reservar(@PathVariable UUID id, @RequestBody ReservaRequest pedido, Authentication auth) {
        return claseService.reservar(id, pedido, auth);
    }

    @DeleteMapping("/reservas/{id}")
    @PreAuthorize("isAuthenticated()")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void soltar(@PathVariable UUID id, Authentication auth) {
        claseService.soltar(id, auth);
    }

    @PutMapping("/reservas/{id}/asistencia")
    @PreAuthorize(PERSONAL)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void asistencia(@PathVariable UUID id, @RequestBody AsistenciaClaseRequest pedido, Authentication auth) {
        claseService.marcarAsistencia(id, pedido.asistio(), auth);
    }
}
