package ni.edu.uam.GimnasioAPI.controllers;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.exceptions.ApiException;
import ni.edu.uam.GimnasioAPI.exceptions.RespuestaError;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Objects;

/**
 * Traduce las excepciones a respuestas con el status HTTP correcto y el mismo mensaje
 * que se le muestra al usuario. El formato del cuerpo lo decide RespuestaError: texto
 * plano por defecto (clientes viejos) o RFC 9457 con "codigo" si el cliente lo pide.
 *
 * Además deja constancia en el log de TODA excepción que pasa por acá, con el método y
 * la ruta que fallaron: en Render el plan free no tiene request logs, así que estas
 * líneas son la única forma de saber qué pasó. El stack trace va al log, nunca al
 * cuerpo de la respuesta.
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    private static final String MENSAJE_GENERICO = "No se pudo procesar la solicitud.";
    private static final String CODIGO_SOLICITUD_INVALIDA = "SOLICITUD_INVALIDA";

    private final RespuestaError respuestaError;

    // Errores de negocio tipados: el status y el código vienen de la excepción.
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<String> handleApi(ApiException ex, HttpServletRequest request) {
        log.warn("{} en {}: {}", ex.getStatus().value(), origen(request), ex.getMessage());
        ResponseEntity<String> respuesta = respuestaError.construir(ex.getStatus(), ex.getCodigo(), ex.getMessage(), request);
        if (ex instanceof ni.edu.uam.GimnasioAPI.exceptions.DemasiadosIntentosException limite) {
            return ResponseEntity.status(respuesta.getStatusCode())
                    .headers(respuesta.getHeaders())
                    .header(org.springframework.http.HttpHeaders.RETRY_AFTER, String.valueOf(limite.getSegundosEspera()))
                    .body(respuesta.getBody());
        }
        return respuesta;
    }

    // Falta de permisos (@PreAuthorize) -> 403
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<String> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        log.warn("403 en {}: {}", origen(request), ex.getMessage());
        return respuestaError.construir(HttpStatus.FORBIDDEN, "ACCESO_DENEGADO",
                "No tienes permisos para realizar esta acción.", request);
    }

    // Credenciales inválidas al iniciar sesión -> 400 a propósito: un 401 dispararía en el
    // web el flujo de "sesión expirada". Va en debug: un login fallido es esperable.
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<String> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        log.debug("Autenticación fallida en {}: {}", origen(request), ex.getMessage());
        return respuestaError.construir(HttpStatus.BAD_REQUEST, "CREDENCIALES_INVALIDAS",
                "Correo o contraseña incorrectos.", request);
    }

    // Validación de @Valid en los DTO -> 400 con el primer mensaje de campo
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<String> handleValidation(MethodArgumentNotValidException ex, HttpServletRequest request) {
        String mensaje = ex.getBindingResult().getFieldErrors().stream()
                .map(org.springframework.validation.FieldError::getDefaultMessage)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse("Datos inválidos en la solicitud.");
        log.warn("400 por validación en {}: {}", origen(request), mensaje);
        return respuestaError.construir(HttpStatus.BAD_REQUEST, "VALIDACION", mensaje, request);
    }

    // Violación de restricciones de BD (ej. correo duplicado) -> 409
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<String> handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Violación de integridad de datos en {}: {}", origen(request), ex.getMostSpecificCause().getMessage());
        if ("/api/auth/register".equals(request.getRequestURI())) {
            return respuestaError.construir(HttpStatus.CONFLICT, "CONFLICTO",
                    "No pudimos crear la cuenta con esos datos. Si ya tienes una cuenta, inicia sesión o recupera tu contraseña.", request);
        }
        return respuestaError.construir(HttpStatus.CONFLICT, "CONFLICTO",
                esCorreoRepetido(ex)
                        ? "Ya existe un registro con esos datos (por ejemplo, el correo ya está en uso)."
                        : "No se pudo guardar: ya existe un registro igual.", request);
    }

    /**
     * Si lo repetido es un correo: se mira el nombre de la restricción, que va en la primera línea del
     * error. La segunda trae los valores, y ahí «correo» puede ser el nombre de cualquier cosa.
     */
    private static boolean esCorreoRepetido(DataIntegrityViolationException ex) {
        return ex.getMostSpecificCause() instanceof java.sql.SQLException sql
                && "23505".equals(sql.getSQLState())
                && sql.getMessage().lines().findFirst().orElse("").matches(".*(email|correo).*");
    }

    // Una dependencia (PostgreSQL, Redis) no responde o agoto el tiempo: no es un error de la
    // peticion ni un bug, es indisponibilidad temporal -> 503 en vez de un 500 generico.
    @ExceptionHandler({DataAccessResourceFailureException.class, QueryTimeoutException.class})
    public ResponseEntity<String> handleDependenciaNoDisponible(RuntimeException ex, HttpServletRequest request) {
        log.error("Dependencia no disponible en {}: {}", origen(request), ex.getMessage(), ex);
        return respuestaError.construir(HttpStatus.SERVICE_UNAVAILABLE, "SERVICIO_NO_DISPONIBLE",
                "El servicio no está disponible temporalmente. Intenta de nuevo en un momento.", request);
    }

    // Otra transaccion tenia bloqueados los mismos datos (timeout de bloqueo, deadlock, version
    // desactualizada). No es un error del servidor ni del usuario: reintentar suele bastar -> 409.
    @ExceptionHandler(ConcurrencyFailureException.class)
    public ResponseEntity<String> handleConcurrencia(ConcurrencyFailureException ex, HttpServletRequest request) {
        log.warn("Conflicto de concurrencia en {}: {}", origen(request), ex.getMostSpecificCause().getMessage());
        return respuestaError.construir(HttpStatus.CONFLICT, "CONFLICTO",
                "Otra operación está modificando los mismos datos. Intenta de nuevo en unos segundos.", request);
    }

    // Excepciones propias de Spring MVC (404 de ruta desconocida, 405, etc.): conservan su status.
    @ExceptionHandler(ErrorResponseException.class)
    public ResponseEntity<String> handleErrorResponse(ErrorResponseException ex, HttpServletRequest request) {
        String detalle = ex.getBody() != null ? ex.getBody().getDetail() : null;
        log.warn("{} en {}: {}", ex.getStatusCode().value(), origen(request), detalle);
        HttpStatus status = HttpStatus.valueOf(ex.getStatusCode().value());
        return respuestaError.construir(status, "ERROR_HTTP",
                detalle != null && !detalle.isBlank() ? detalle : MENSAJE_GENERICO, request);
    }

    // El cuerpo no se pudo leer: JSON roto, vacío o con bytes que no son UTF-8 válido. Es un error
    // de quien llama -> 400. Antes caía en el manejador genérico y respondía 500.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<String> handleCuerpoIlegible(HttpMessageNotReadableException ex, HttpServletRequest request) {
        log.warn("400 cuerpo ilegible en {}: {}", origen(request), paraLog(ex.getMostSpecificCause().getMessage()));
        return respuestaError.construir(HttpStatus.BAD_REQUEST, CODIGO_SOLICITUD_INVALIDA,
                "El cuerpo de la solicitud no es un JSON válido en UTF-8.", request);
    }

    // Un parámetro o segmento de ruta con un tipo equivocado (p. ej. un UUID que no lo es) -> 400.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<String> handleTipoInvalido(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        log.warn("400 parámetro inválido en {}: {}={}", origen(request), ex.getName(), paraLog(ex.getValue()));
        return respuestaError.construir(HttpStatus.BAD_REQUEST, CODIGO_SOLICITUD_INVALIDA,
                "El valor de «" + ex.getName() + "» no es válido.", request);
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<String> handleRuntime(RuntimeException ex, HttpServletRequest request) {
        String mensaje = ex.getMessage();
        boolean conMensaje = mensaje != null && !mensaje.isBlank();
        boolean pelada = ex.getClass() == RuntimeException.class;

        // Legado sin migrar: RuntimeException pelada, sin cause y con un mensaje escrito para
        // el usuario. Se mantiene 400 para no cambiar lo que todavía no se tipó.
        if (pelada && ex.getCause() == null && conMensaje) {
            log.warn("400 en {}: {}", origen(request), mensaje);
            return respuestaError.construir(HttpStatus.BAD_REQUEST, "REGLA_NEGOCIO", mensaje, request);
        }

        // Falla técnica. Con cause (fallo real envuelto con un mensaje en español, p.ej.
        // "No se pudo firmar el QR de asistencia") se conserva ese mensaje; cualquier otra
        // subclase (NPE, etc.) o sin mensaje es un bug, y su texto no es para el usuario.
        log.error("Error inesperado en {}", origen(request), ex);
        String paraUsuario = pelada && ex.getCause() != null && conMensaje ? mensaje : MENSAJE_GENERICO;
        return respuestaError.construir(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO", paraUsuario, request);
    }

    // Red de seguridad: lo que no sea RuntimeException tampoco puede quedar sin rastro.
    @ExceptionHandler(Exception.class)
    public ResponseEntity<String> handleGenerico(Exception ex, HttpServletRequest request) {
        // Las excepciones de Spring MVC que no heredan de ErrorResponseException (método no
        // permitido, tipo de contenido no soportado, parámetro obligatorio faltante, ruta
        // inexistente) traen su propio status 4xx: antes todas salían como 500.
        if (ex instanceof ErrorResponse mvc && mvc.getStatusCode().is4xxClientError()) {
            HttpStatus status = HttpStatus.valueOf(mvc.getStatusCode().value());
            log.warn("{} en {}: {}", status.value(), origen(request), ex.getMessage());
            ResponseEntity<String> respuesta = respuestaError.construir(status, CODIGO_SOLICITUD_INVALIDA,
                    mensajeCliente(status), request);
            // Conserva cabeceras útiles como Allow (405) o Accept (415).
            return ResponseEntity.status(status)
                    .headers(respuesta.getHeaders())
                    .headers(mvc.getHeaders())
                    .body(respuesta.getBody());
        }
        log.error("Error no controlado en {}", origen(request), ex);
        return respuestaError.construir(HttpStatus.INTERNAL_SERVER_ERROR, "ERROR_INTERNO", MENSAJE_GENERICO, request);
    }

    /** Mensaje en español para los errores 4xx propios de Spring (su texto original es en inglés). */
    private static String mensajeCliente(HttpStatus status) {
        return switch (status) {
            case NOT_FOUND -> "La ruta solicitada no existe.";
            case METHOD_NOT_ALLOWED -> "Esta ruta no admite ese método HTTP.";
            case NOT_ACCEPTABLE -> "No se puede responder en el formato pedido.";
            case UNSUPPORTED_MEDIA_TYPE -> "Tipo de contenido no soportado. Envía los datos como JSON.";
            case PAYLOAD_TOO_LARGE -> "La solicitud es demasiado grande.";
            default -> "Faltan datos o algún parámetro no es válido.";
        };
    }

    /**
     * Lo que escribe quien llama (un segmento de ruta ya decodificado, un trozo del JSON) va al log
     * en una sola línea y recortado: con un %0A en la ruta se podían inventar líneas de log falsas.
     */
    static String paraLog(Object valor) {
        if (valor == null) {
            return "null";
        }
        String limpio = String.valueOf(valor).replaceAll("\\p{Cntrl}", "_");
        return limpio.length() > 200 ? limpio.substring(0, 200) + "…" : limpio;
    }

    /** Método + ruta de la petición, para reemplazar lo que darían los request logs. */
    private String origen(HttpServletRequest request) {
        if (request == null) {
            return "petición desconocida";
        }
        return request.getMethod() + " " + request.getRequestURI();
    }
}
