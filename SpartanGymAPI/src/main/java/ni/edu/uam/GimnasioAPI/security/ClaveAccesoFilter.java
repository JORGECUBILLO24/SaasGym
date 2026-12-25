package ni.edu.uam.GimnasioAPI.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.GimnasioSuspendidoException;
import ni.edu.uam.GimnasioAPI.exceptions.RespuestaError;
import ni.edu.uam.GimnasioAPI.services.ClaveAccesoService;
import ni.edu.uam.GimnasioAPI.services.ClaveAccesoService.Clave;
import ni.edu.uam.GimnasioAPI.services.TenantLookupService;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Entrada de lo que no es una persona: las puertas («/api/puerta») y los sistemas del gimnasio («/api/v1»).
 * La clave va en «X-Clave» y dice de qué gimnasio es. Fuera de esas dos rutas no sirve para nada.
 */
@Component
@RequiredArgsConstructor
public class ClaveAccesoFilter extends OncePerRequestFilter {

    public static final String CABECERA = "X-Clave";

    private final ClaveAccesoService claves;
    private final TenantLookupService gimnasios;
    private final RespuestaError respuestaError;

    static boolean esSuya(HttpServletRequest request) {
        return tipo(request) != null;
    }

    private static String tipo(HttpServletRequest request) {
        String ruta = request.getRequestURI().substring(request.getContextPath().length());
        if (ruta.startsWith("/api/puerta/")) {
            return ClaveAccesoService.PUERTA;
        }
        return ruta.startsWith("/api/v1/") ? ClaveAccesoService.SISTEMA : null;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !esSuya(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain cadena)
            throws ServletException, IOException {
        Clave clave = claves.buscar(request.getHeader(CABECERA), tipo(request)).orElse(null);
        if (clave == null) {
            respuestaError.escribir(response, HttpStatus.UNAUTHORIZED, "CLAVE_INVALIDA",
                    "La clave no es válida o la quitaron. Va en la cabecera " + CABECERA + ".", request);
            return;
        }
        if (!gimnasios.gimnasioActivo(clave.gimnasioId())) {
            respuestaError.escribir(response, HttpStatus.FORBIDDEN, GimnasioSuspendidoException.CODIGO_GENERAL,
                    GimnasioSuspendidoException.MENSAJE_GENERAL, request);
            return;
        }
        TenantContext.setTenant(clave.gimnasioId());
        try {
            var contexto = SecurityContextHolder.createEmptyContext();
            contexto.setAuthentication(new UsernamePasswordAuthenticationToken(clave, null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + clave.tipo()))));
            SecurityContextHolder.setContext(contexto);
            cadena.doFilter(request, response);
        } finally {
            TenantContext.clear();
        }
    }
}
