package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.MensajeGlobalRequest;
import ni.edu.uam.GimnasioAPI.dto.NotificacionGlobalResponse;
import ni.edu.uam.GimnasioAPI.models.Notificacion;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/notificaciones")
@RequiredArgsConstructor
public class NotificacionController {

    private final NotificacionService notificacionService;
    private final NotificacionRepository notificacionRepository;

    @GetMapping("/globales")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public ResponseEntity<List<NotificacionGlobalResponse>> listarGlobales() {
        return ResponseEntity.ok(notificacionRepository.findByUsuarioIsNullOrderByFechaCreacionDesc().stream()
                .map(NotificacionGlobalResponse::desde)
                .toList());
    }

    @PostMapping("/globales")
    @PreAuthorize("hasAnyRole('SUPERADMIN', 'ADMIN')")
    public ResponseEntity<NotificacionGlobalResponse> crearGlobal(@RequestBody MensajeGlobalRequest request) {
        String tipo = request.getTipo() == null || request.getTipo().isBlank() ? "General" : request.getTipo().trim();
        String titulo = request.getTitulo() == null || request.getTitulo().isBlank()
                ? "Aviso global"
                : request.getTitulo().trim();
        String mensaje = request.getMensaje() == null ? "" : request.getMensaje().trim();
        // Antes un cuerpo vacío publicaba un aviso en blanco y además se lo enviaba por correo a todos.
        if (mensaje.isEmpty()) {
            throw new ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException("Escribe el mensaje del aviso.");
        }
        // Los mismos límites de la tabla (V1): más largo terminaba en un 500 al guardar.
        if (mensaje.length() > 500 || titulo.length() > 120 || tipo.length() > 30) {
            throw new ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException(
                    "El aviso es demasiado largo: título hasta 120 caracteres y mensaje hasta 500.");
        }

        Notificacion notificacion = notificacionService.registrarNotificacion(
                null,
                tipo,
                titulo,
                mensaje
        );
        notificacionService.enviarCorreoGlobal(TenantContext.requireTenantId(), tipo, titulo, mensaje);
        return ResponseEntity.ok(NotificacionGlobalResponse.desde(notificacion));
    }
}
