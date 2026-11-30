package ni.edu.uam.GimnasioAPI.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import ni.edu.uam.GimnasioAPI.exceptions.CambioPasswordRequeridoException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Con una contraseña temporal (la puso administración) la cuenta solo puede iniciar o cerrar
 * sesión, cambiar la contraseña y leer la marca del gimnasio. Todo lo demás responde 403
 * CAMBIO_PASSWORD_REQUERIDO: el cambio es obligatorio también para quien llame a la API
 * directamente, no solo en el panel.
 */
@Component
public class ClaveTemporalInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication actual = SecurityContextHolder.getContext().getAuthentication();
        if (actual != null && actual.getPrincipal() instanceof UserDetailsImpl detalles
                && Boolean.TRUE.equals(detalles.getUsuario().getDebeCambiarPassword())
                && !permitido(request)) {
            throw new CambioPasswordRequeridoException();
        }
        return true;
    }

    static boolean permitido(HttpServletRequest request) {
        String ruta = request.getRequestURI().substring(request.getContextPath().length());
        return ruta.startsWith("/api/auth/")
                || ("GET".equalsIgnoreCase(request.getMethod()) && ruta.equals("/api/configuracion"));
    }
}
