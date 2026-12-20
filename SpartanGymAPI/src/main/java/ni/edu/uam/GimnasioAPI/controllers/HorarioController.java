package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.DiaEspecialRequest;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.DiaHorario;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.HorarioGeneralRequest;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.HorarioGeneralResponse;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.HorarioResponse;
import ni.edu.uam.GimnasioAPI.services.HorarioService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/**
 * Horario del gimnasio. Cualquiera con sesión en el gimnasio lo consulta (el socio en la app,
 * recepción y el admin en la web); solo el admin lo cambia.
 */
@RestController
@RequestMapping("/api/horario")
@RequiredArgsConstructor
public class HorarioController {

    private final HorarioService horarioService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<HorarioResponse> horario(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(horarioService.horario(desde, hasta));
    }

    @PutMapping("/general")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public HorarioGeneralResponse guardarGeneral(@RequestBody HorarioGeneralRequest request) {
        return horarioService.guardarGeneral(request);
    }

    @PutMapping("/dias/{fecha}")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public DiaHorario guardarDia(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha,
                                 @RequestBody DiaEspecialRequest request) {
        return horarioService.guardarDia(fecha, request);
    }

    @DeleteMapping("/dias/{fecha}")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public ResponseEntity<Void> quitarDia(@PathVariable @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fecha) {
        horarioService.quitarDia(fecha);
        return ResponseEntity.noContent().build();
    }
}
