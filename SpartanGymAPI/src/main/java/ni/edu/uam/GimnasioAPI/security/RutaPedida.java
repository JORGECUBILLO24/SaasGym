package ni.edu.uam.GimnasioAPI.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.servlet.HandlerMapping;

/** El patrón del endpoint que va a atender la petición, como «/api/pagos/{idPago}/anular». */
final class RutaPedida {

    private RutaPedida() {
    }

    /** La dirección tal cual no sirve para decidir: el cliente puede escribirla codificada. */
    static String de(HttpServletRequest request) {
        Object patron = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        return patron != null ? patron.toString() : request.getRequestURI().substring(request.getContextPath().length());
    }
}
