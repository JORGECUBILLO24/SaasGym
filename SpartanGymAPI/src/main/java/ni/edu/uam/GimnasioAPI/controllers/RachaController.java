package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.DiaCierreRequest;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.DiaCierreResponse;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.MiRachaResponse;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RecompensaRequest;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RecompensaResponse;
import ni.edu.uam.GimnasioAPI.services.RachaService;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Rachas de asistencia. El socio consulta la suya; el admin define las recompensas
 * (opcionales) que la app muestra al alcanzar cierta cantidad de días seguidos.
 */
@RestController
@RequestMapping("/api/rachas")
@RequiredArgsConstructor
public class RachaController {

    private final RachaService rachaService;

    @GetMapping("/mia")
    @PreAuthorize("hasAuthority('ROLE_SOCIO')")
    public ResponseEntity<MiRachaResponse> mia(Authentication auth) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(rachaService.miRacha(auth));
    }

    @GetMapping("/recompensas")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public List<RecompensaResponse> recompensas() {
        return rachaService.listar();
    }

    @PostMapping("/recompensas")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public RecompensaResponse crear(@RequestBody RecompensaRequest request) {
        return rachaService.crear(request);
    }

    @PutMapping("/recompensas/{id}")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public RecompensaResponse actualizar(@PathVariable UUID id, @RequestBody RecompensaRequest request) {
        return rachaService.actualizar(id, request);
    }

    // Días en que el gimnasio cierra: no cuentan como falta para la racha.
    @GetMapping("/dias-cierre")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public List<DiaCierreResponse> diasCierre() {
        return rachaService.diasCierre();
    }

    @PostMapping("/dias-cierre")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public DiaCierreResponse agregarDiaCierre(@RequestBody DiaCierreRequest request) {
        return rachaService.agregarDiaCierre(request);
    }

    @DeleteMapping("/dias-cierre/{id}")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public ResponseEntity<Void> quitarDiaCierre(@PathVariable UUID id) {
        rachaService.quitarDiaCierre(id);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/recompensas/{id}")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public ResponseEntity<Void> eliminar(@PathVariable UUID id) {
        rachaService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}
