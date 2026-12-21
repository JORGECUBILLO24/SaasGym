package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.*;
import ni.edu.uam.GimnasioAPI.services.ConfirmacionCambioCorreo;
import ni.edu.uam.GimnasioAPI.services.PersonalService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/personal")
@RequiredArgsConstructor
public class PersonalController {
    private final PersonalService personalService;
    private final ConfirmacionCambioCorreo confirmacionCambioCorreo;

    // Recepción lo usa en solo lectura para mostrar su equipo en el perfil.
    @GetMapping
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN', 'RECEPCIONISTA')")
    public ResponseEntity<List<PersonalResponse>> listar() {
        return ResponseEntity.ok(personalService.listarPersonal());
    }

    @PatchMapping("/{usuarioId}/rol")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public ResponseEntity<PersonalResponse> actualizarRol(@PathVariable UUID usuarioId, @RequestBody ActualizarRolRequest request) {
        return ResponseEntity.ok(personalService.actualizarRol(usuarioId, request.getRol()));
    }

    @PatchMapping("/{usuarioId}/sucursal")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public ResponseEntity<PersonalResponse> actualizarSucursal(@PathVariable UUID usuarioId,
                                                               @RequestBody ActualizarSucursalRequest request) {
        return ResponseEntity.ok(personalService.actualizarSucursal(usuarioId, request.getSucursalId()));
    }

    @DeleteMapping("/{usuarioId}")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public ResponseEntity<PersonalResponse> desactivar(@PathVariable UUID usuarioId) {
        return ResponseEntity.ok(personalService.desactivarPersonal(usuarioId));
    }

    @PostMapping("/registrar")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public ResponseEntity<AuthResponse> registrar(@RequestBody RegisterPersonalRequest request) {
        return ResponseEntity.ok(personalService.registrarPersonal(request));
    }

    @PutMapping("/me")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN', 'RECEPCIONISTA', 'ENTRENADOR')")
    public ResponseEntity<PersonalResponse> actualizarPerfil(@RequestBody ActualizarPerfilRequest request, Authentication auth) {
        confirmacionCambioCorreo.exigir(auth.getName(), request.getEmail(), request.getPasswordActual());
        return ResponseEntity.ok(personalService.actualizarPerfilActual(auth, request));
    }
}
