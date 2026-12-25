package ni.edu.uam.GimnasioAPI.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.SinPermisoException;
import ni.edu.uam.GimnasioAPI.services.PuestoService;
import ni.edu.uam.GimnasioAPI.util.Permiso;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Lo que el puesto de la persona no incluye responde 403, también llamando a la API directamente. */
@Component
@RequiredArgsConstructor
public class PermisoInterceptor implements HandlerInterceptor {

    private final PuestoService puestos;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Authentication actual = SecurityContextHolder.getContext().getAuthentication();
        if (actual == null || !(actual.getPrincipal() instanceof UserDetailsImpl detalles)) {
            return true;
        }
        Permiso.Regla regla = Permiso.para(request.getMethod(), RutaPedida.de(request));
        if (regla.exige() == Permiso.Exigencia.NADA) {
            return true;
        }
        // Se lee en cada petición: quitar un permiso vale al momento, sin esperar a que vuelva a entrar.
        var suyos = puestos.permisosDe(detalles.getUsuario().getId());
        if (suyos.isPresent() && (regla.exige() == Permiso.Exigencia.SIN_PUESTO || !suyos.get().contains(regla.permiso()))) {
            throw new SinPermisoException();
        }
        return true;
    }
}
