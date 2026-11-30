package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/** La cuenta tiene una contraseña temporal: hasta cambiarla solo puede usar /api/auth/**. */
public class CambioPasswordRequeridoException extends ApiException {
    public CambioPasswordRequeridoException() {
        super(HttpStatus.FORBIDDEN, "CAMBIO_PASSWORD_REQUERIDO",
                "Debes cambiar tu contraseña temporal antes de continuar.");
    }
}
