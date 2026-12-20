package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/** El proveedor de IA no está configurado, no responde o devolvió algo inservible: 503. */
public class ServicioIaNoDisponibleException extends ApiException {

    public ServicioIaNoDisponibleException(String mensaje) {
        super(HttpStatus.SERVICE_UNAVAILABLE, "IA_NO_DISPONIBLE", mensaje);
    }
}
