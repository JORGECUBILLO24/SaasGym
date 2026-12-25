package ni.edu.uam.GimnasioAPI.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.FueraDelPlanException;
import ni.edu.uam.GimnasioAPI.services.LimitesPlanService;
import ni.edu.uam.GimnasioAPI.util.ModuloPlan;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/** Lo que el plan no incluye no se puede cambiar, tampoco llamando a la API directamente. */
@Component
@RequiredArgsConstructor
public class ModuloPlanInterceptor implements HandlerInterceptor {

    private final LimitesPlanService limitesPlan;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        ModuloPlan modulo = ModuloPlan.delCambio(request.getMethod(),
                request.getRequestURI().substring(request.getContextPath().length()));
        if (modulo != null && !limitesPlan.incluye(modulo)) {
            throw new FueraDelPlanException(modulo);
        }
        return true;
    }
}
