package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.ResumenResponse;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SesionDeEjercicio;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SincronizarRequest;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SincronizarResponse;
import ni.edu.uam.GimnasioAPI.services.LecturaEntrenamientoService;
import ni.edu.uam.GimnasioAPI.services.SincronizacionEntrenamientoService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;

/**
 * Registro de entrenamiento del socio. Cada socio ve y registra solo lo suyo (el socio sale de
 * la sesión) y las respuestas no se guardan en cachés.
 */
@RestController
@RequestMapping("/api/entrenamientos")
@PreAuthorize("hasAuthority('ROLE_SOCIO')")
@RequiredArgsConstructor
public class EntrenamientoController {

    private final SincronizacionEntrenamientoService sincronizacionService;
    private final LecturaEntrenamientoService lecturaService;

    /** Crea, corrige y borra series. Se puede reintentar: el mismo envío no duplica nada. */
    @PostMapping("/sincronizar")
    public ResponseEntity<SincronizarResponse> sincronizar(@RequestBody SincronizarRequest request, Authentication auth) {
        return privado(sincronizacionService.sincronizar(request, auth));
    }

    /** Última vez y récord de cada ejercicio de sus rutinas. */
    @GetMapping("/resumen")
    public ResponseEntity<ResumenResponse> resumen(Authentication auth) {
        return privado(lecturaService.resumen(auth));
    }

    /**
     * Las últimas sesiones con un ejercicio, de la más reciente a la más vieja.
     *
     * @param antesDe solo sesiones de días anteriores a este; sin él, desde la última
     * @param limite  cuántas sesiones: 10 si no se indica y 50 como máximo
     */
    @GetMapping("/ejercicios/{ejercicioId}/series")
    public ResponseEntity<List<SesionDeEjercicio>> historial(
            @PathVariable Long ejercicioId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate antesDe,
            @RequestParam(defaultValue = "10") int limite,
            Authentication auth
    ) {
        return privado(lecturaService.historial(ejercicioId, antesDe, limite, auth));
    }

    private static <T> ResponseEntity<T> privado(T cuerpo) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(cuerpo);
    }
}
