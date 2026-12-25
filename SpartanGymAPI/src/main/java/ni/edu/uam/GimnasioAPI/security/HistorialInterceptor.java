package ni.edu.uam.GimnasioAPI.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.services.EnviosUnicos;
import ni.edu.uam.GimnasioAPI.services.HistorialService;
import ni.edu.uam.GimnasioAPI.util.AccionHistorial;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import java.util.Map;
import java.util.Set;

/** Anota en el historial cada cambio que hizo alguien del personal y terminó bien. */
@Component
@RequiredArgsConstructor
public class HistorialInterceptor implements HandlerInterceptor {

    private static final Set<String> PERSONAL = Set.of("ROLE_ADMIN", "ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR");

    private final HistorialService historial;

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception error) {
        // Un envío repetido devuelve la respuesta de la primera vez: el cambio se hizo una sola.
        if (error != null || response.getStatus() >= 400 || response.getHeader(EnviosUnicos.CABECERA_REPETIDO) != null) {
            return;
        }
        String accion = AccionHistorial.de(request.getMethod(), RutaPedida.de(request)).orElse(null);
        var actual = SecurityContextHolder.getContext().getAuthentication();
        if (accion == null || actual == null || !(actual.getPrincipal() instanceof UserDetailsImpl detalles)) {
            return;
        }
        String rol = detalles.getUsuario().nombreRol();
        if (PERSONAL.contains(rol)) {
            historial.anotar(detalles.getUsername(), rol, accion, socioDeLaRuta(request), CambiosDePeticion.actual());
        }
    }

    /** El id de la persona de la dirección, por si lo que se guardó no dice de quién era. */
    private static String socioDeLaRuta(HttpServletRequest request) {
        if (request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> partes) {
            Object id = partes.get("socioId") != null ? partes.get("socioId") : partes.get("usuarioId");
            return id == null ? null : id.toString();
        }
        return null;
    }
}
