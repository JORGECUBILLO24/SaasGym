package ni.edu.uam.GimnasioAPI.controllers;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ConversacionDtos.*;
import ni.edu.uam.GimnasioAPI.services.MensajeriaService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class ConversacionController {
    private final MensajeriaService mensajeriaService;

    @GetMapping("/conversaciones")
    @PreAuthorize("hasAnyRole('SOCIO', 'ENTRENADOR')")
    public List<ConversacionResponse> listar(Authentication auth) {
        return mensajeriaService.listar(auth);
    }

    @PostMapping("/conversaciones")
    @PreAuthorize("hasRole('SOCIO')")
    public ConversacionResponse abrir(Authentication auth) {
        return mensajeriaService.abrir(auth);
    }

    @GetMapping("/conversaciones/{id}/mensajes")
    @PreAuthorize("hasAnyRole('SOCIO', 'ENTRENADOR')")
    public List<MensajeResponse> mensajes(@PathVariable UUID id,
                                          @RequestParam(required = false) Instant despues,
                                          Authentication auth) {
        return mensajeriaService.mensajes(id, despues, auth);
    }

    @PostMapping("/conversaciones/{id}/mensajes")
    @PreAuthorize("hasAnyRole('SOCIO', 'ENTRENADOR')")
    public MensajeResponse enviar(@PathVariable UUID id, @RequestBody EnviarMensajeRequest request,
                                  Authentication auth) {
        return mensajeriaService.enviar(id, request, auth);
    }

    @PostMapping("/conversaciones/{id}/leido")
    @PreAuthorize("hasAnyRole('SOCIO', 'ENTRENADOR')")
    public ResponseEntity<Void> marcarLeidos(@PathVariable UUID id, @Valid @RequestBody MarcarLeidosRequest request,
                                             Authentication auth) {
        mensajeriaService.marcarLeidos(id, request.mensajeIds(), auth);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/mensajes/no-leidos")
    @PreAuthorize("hasAnyRole('SOCIO', 'ENTRENADOR')")
    public NoLeidosResponse noLeidos(Authentication auth) {
        return mensajeriaService.noLeidos(auth);
    }

    @PutMapping("/socios/{id}/entrenador")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    public ResponseEntity<Void> asignarEntrenador(@PathVariable UUID id,
                                                   @RequestBody AsignarEntrenadorRequest request,
                                                   Authentication auth) {
        mensajeriaService.asignarEntrenador(id, request, auth);
        return ResponseEntity.noContent().build();
    }
}
