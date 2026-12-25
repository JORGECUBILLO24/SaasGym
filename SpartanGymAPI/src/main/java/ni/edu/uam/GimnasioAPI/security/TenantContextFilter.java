package ni.edu.uam.GimnasioAPI.security;

import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.GimnasioSuspendidoException;
import ni.edu.uam.GimnasioAPI.exceptions.RespuestaError;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.services.TenantLookupService;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class TenantContextFilter extends OncePerRequestFilter {

    static final String SLUG_HEADER = "X-Gimnasio-Slug";
    private static final String PREFIJO_BEARER = "Bearer ";
    static final int MAXIMO_CUERPO_LOGIN = 16 * 1024;

    private final JwtService jwtService;
    private final TenantLookupService tenantLookupService;
    private final CookieSesion cookieSesion;
    private final ObjectMapper objectMapper;
    private final RespuestaError respuestaError;

    /** Puertas y otros sistemas traen su gimnasio en la clave: los atiende ClaveAccesoFilter. */
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return ClaveAccesoFilter.esSuya(request);
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            jakarta.servlet.FilterChain filterChain
    ) throws jakarta.servlet.ServletException, IOException {
        TenantContext.clear();
        try {
            HttpServletRequest scopedRequest;
            try {
                scopedRequest = resolverTenant(request, response);
            } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
                respuestaError.escribir(response, HttpStatus.UNAUTHORIZED,
                        "SESION_INVALIDA", "Tu sesión expiró o no es válida. Inicia sesión nuevamente.", request);
                return;
            }
            if (scopedRequest == null) {
                return;
            }
            filterChain.doFilter(scopedRequest, response);
        } finally {
            TenantContext.clear();
        }
    }

    private HttpServletRequest resolverTenant(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        if (esDelProducto(request)) {
            // No es de ningún gimnasio: una sesión vencida o de uno suspendido no debe dejar sin planes la portada.
            return request;
        }
        if (esLogin(request) || esLoginPlataforma(request)) {
            CachedBodyRequest cachedRequest = new CachedBodyRequest(request);
            // El login se lee entero en memoria para sacar el slug: con tope, para que un cuerpo
            // enorme (sin iniciar sesión) no se pueda usar para llenar la memoria de la API.
            if (cachedRequest.body.length > MAXIMO_CUERPO_LOGIN) {
                respuestaError.escribir(response, HttpStatus.PAYLOAD_TOO_LARGE,
                        "CUERPO_DEMASIADO_GRANDE", "La solicitud de inicio de sesión es demasiado grande.", request);
                return null;
            }
            if (esLoginPlataforma(request)) {
                // Aquí el gimnasio no se elige: si el cuerpo trae un slug, no se mira.
                TenantContext.setTenant(Gimnasio.PLATAFORMA_ID);
                return cachedRequest;
            }
            String slug = slugEnBody(cachedRequest);
            return resolverPorSlug(slug, request, response, cachedRequest);
        }

        if (usaSlugParaAutenticacionPublica(request)) {
            return resolverPorSlug(
                    request.getHeader(SLUG_HEADER), request, response, request
            );
        }

        String slugPublico = request.getHeader(SLUG_HEADER);
        if (requiereSlugPublico(request) && slugPublico != null && !slugPublico.isBlank()) {
            return resolverPorSlug(slugPublico, request, response, request);
        }

        String token = tokenDe(request);
        if (token != null) {
            try {
                UUID gimnasioId = jwtService.extractGimnasioId(token);
                if (!tenantLookupService.gimnasioActivo(gimnasioId)) {
                    cortarSesion(gimnasioId, token, request, response);
                    return null;
                }
                TenantContext.setTenant(gimnasioId);
                return request;
            } catch (io.jsonwebtoken.JwtException | IllegalArgumentException e) {
                if (!requiereSlugPublico(request)) {
                    throw e;
                }
            }
        }

        if (!requiereSlugPublico(request)) {
            return request;
        }
        return resolverPorSlug(request.getHeader(SLUG_HEADER), request, response, request);
    }

    private HttpServletRequest resolverPorSlug(
            String slug,
            HttpServletRequest request,
            HttpServletResponse response,
            HttpServletRequest scopedRequest
    ) throws IOException {
        if (slug == null || slug.isBlank()) {
            respuestaError.escribir(response, HttpStatus.BAD_REQUEST,
                    "GIMNASIO_REQUERIDO", "Indica el slug del gimnasio.", request);
            return null;
        }
        UUID gimnasioId = tenantLookupService.buscarGimnasioActivoPorSlug(slug).orElse(null);
        if (gimnasioId == null) {
            gimnasioId = tenantLookupService.buscarSuspendidoPorPagoPorSlug(slug).orElse(null);
            if (gimnasioId != null && !sigueConElGimnasioSuspendido(request)) {
                respuestaError.escribir(response, HttpStatus.FORBIDDEN, GimnasioSuspendidoException.CODIGO_GENERAL,
                        GimnasioSuspendidoException.MENSAJE_GENERAL, request);
                return null;
            }
        }
        if (gimnasioId == null && tenantLookupService.suspendidoAMano(slug)) {
            respuestaError.escribir(response, HttpStatus.FORBIDDEN, GimnasioSuspendidoException.CODIGO_GENERAL,
                    GimnasioSuspendidoException.MENSAJE_GENERAL, request);
            return null;
        }
        if (gimnasioId == null) {
            respuestaError.escribir(response, HttpStatus.NOT_FOUND,
                    "GIMNASIO_NO_ENCONTRADO", "No se encontró un gimnasio activo con ese slug.", request);
            return null;
        }
        TenantContext.setTenant(gimnasioId);
        return scopedRequest;
    }

    /**
     * Las sesiones abiertas se cortan en cada petición, con un 401 que la web y la app ya saben manejar.
     * Que es por falta de pago se le dice solo a quien ahora mismo es dueño.
     */
    private void cortarSesion(UUID gimnasioId, String token, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        boolean esDueno = tenantLookupService.suspendidoPorPago(gimnasioId)
                && tenantLookupService.esSesionDeDueno(gimnasioId, jwtService.extractUsername(token), jwtService.extractVersion(token));
        respuestaError.escribir(response, HttpStatus.UNAUTHORIZED,
                esDueno ? GimnasioSuspendidoException.CODIGO_DUENO : GimnasioSuspendidoException.CODIGO_GENERAL,
                esDueno ? GimnasioSuspendidoException.MENSAJE_DUENO : GimnasioSuspendidoException.MENSAJE_GENERAL, request);
    }

    /**
     * Lo único que atiende un gimnasio suspendido por pago: la marca, para pintar el inicio de sesión, y
     * el intento de entrar. Ese pasa para poder responder según quién es, después de comprobarlo; la
     * sesión la niega AuthService.iniciarSesion.
     */
    private static boolean sigueConElGimnasioSuspendido(HttpServletRequest request) {
        return esLogin(request)
                || (HttpMethod.POST.matches(request.getMethod()) && "/api/auth/google".equals(request.getRequestURI()))
                || (HttpMethod.GET.matches(request.getMethod()) && "/api/configuracion".equals(request.getRequestURI()));
    }

    private String tokenDe(HttpServletRequest request) {
        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith(PREFIJO_BEARER)) {
            String bearer = authHeader.substring(PREFIJO_BEARER.length()).trim();
            return bearer.isEmpty() ? null : bearer;
        }
        return cookieSesion.leer(request);
    }

    private String slugEnBody(CachedBodyRequest request) throws IOException {
        try {
            JsonNode body = objectMapper.readTree(request.body());
            JsonNode slug = body == null ? null : body.get("gimnasioSlug");
            return slug == null || slug.isNull() ? null : slug.asText();
        } catch (JacksonException e) {
            return null;
        }
    }

    private static boolean esDelProducto(HttpServletRequest request) {
        return HttpMethod.GET.matches(request.getMethod()) && "/api/producto".equals(request.getRequestURI());
    }

    private static boolean esLogin(HttpServletRequest request) {
        return HttpMethod.POST.matches(request.getMethod())
                && "/api/auth/login".equals(request.getRequestURI());
    }

    private static boolean esLoginPlataforma(HttpServletRequest request) {
        return HttpMethod.POST.matches(request.getMethod())
                && "/api/auth/plataforma/login".equals(request.getRequestURI());
    }

    private static boolean usaSlugParaAutenticacionPublica(HttpServletRequest request) {
        String path = request.getRequestURI();
        return HttpMethod.POST.matches(request.getMethod())
                && ("/api/auth/google".equals(path)
                || "/api/auth/register".equals(path)
                || "/api/auth/verificar-correo".equals(path)
                || "/api/auth/reenviar-codigo".equals(path)
                || "/api/auth/forgot-password".equals(path)
                || "/api/auth/reset-password".equals(path));
    }

    private static boolean requiereSlugPublico(HttpServletRequest request) {
        String path = request.getRequestURI();
        if (HttpMethod.GET.matches(request.getMethod())
                && ("/api/configuracion".equals(path) || "/api/sucursales/disponibles".equals(path)
                || "/api/gimnasio-publico".equals(path) || "/api/gimnasio-publico/fotos".equals(path))) {
            return true;
        }
        return HttpMethod.POST.matches(request.getMethod())
                && ("/api/auth/google".equals(path)
                || "/api/auth/register".equals(path)
                || "/api/auth/verificar-correo".equals(path)
                || "/api/auth/reenviar-codigo".equals(path)
                || "/api/auth/forgot-password".equals(path)
                || "/api/auth/reset-password".equals(path));
    }

    private static final class CachedBodyRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        private CachedBodyRequest(HttpServletRequest request) throws IOException {
            super(request);
            this.body = request.getInputStream().readNBytes(MAXIMO_CUERPO_LOGIN + 1);
        }

        private byte[] body() {
            return body.clone();
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream input = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public int read() {
                    return input.read();
                }

                @Override
                public boolean isFinished() {
                    return input.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    if (readListener == null) {
                        throw new IllegalArgumentException("ReadListener no puede ser nulo.");
                    }
                    try {
                        if (isFinished()) {
                            readListener.onAllDataRead();
                        } else {
                            readListener.onDataAvailable();
                        }
                    } catch (IOException e) {
                        readListener.onError(e);
                    }
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
