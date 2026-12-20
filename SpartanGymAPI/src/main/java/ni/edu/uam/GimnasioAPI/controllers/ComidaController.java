package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.AnalizarComidaRequest;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.ComidaResponse;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.DiaComidasResponse;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.PropuestaComidaResponse;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.RegistrarComidaRequest;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.ResumenDiaResponse;
import ni.edu.uam.GimnasioAPI.services.ComidaService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Diario de comidas del socio. Cada socio ve y registra solo lo suyo (el socio sale de la
 * sesión). Son datos de salud: las respuestas no se guardan en cachés.
 */
@RestController
@RequestMapping("/api/comidas")
@PreAuthorize("hasAuthority('ROLE_SOCIO')")
@RequiredArgsConstructor
public class ComidaController {

    private final ComidaService comidaService;

    /** Foto → nombre e ingredientes propuestos. No guarda nada. */
    @PostMapping("/analizar")
    public ResponseEntity<PropuestaComidaResponse> analizar(@RequestBody AnalizarComidaRequest request, Authentication auth) {
        return privado(comidaService.analizar(request, auth));
    }

    /** Cantidades confirmadas → comida registrada con sus calorías. */
    @PostMapping
    public ResponseEntity<ComidaResponse> registrar(@RequestBody RegistrarComidaRequest request, Authentication auth) {
        return privado(comidaService.registrar(request, auth));
    }

    @GetMapping("/dia")
    public ResponseEntity<ResumenDiaResponse> dia(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
            Authentication auth
    ) {
        return privado(comidaService.resumen(fecha, auth));
    }

    /** Calorías por día (tira de días de la app). Sin fechas: los últimos 7 días. */
    @GetMapping("/dias")
    public ResponseEntity<List<DiaComidasResponse>> dias(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta,
            Authentication auth
    ) {
        return privado(comidaService.dias(desde, hasta, auth));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable UUID id, Authentication auth) {
        comidaService.eliminar(id, auth);
        return ResponseEntity.noContent().build();
    }

    private static <T> ResponseEntity<T> privado(T cuerpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cuerpo);
    }
}
