package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/** El rol lo permite, pero el puesto de la persona no. */
public class SinPermisoException extends ApiException {

    public SinPermisoException() {
        super(HttpStatus.FORBIDDEN, "SIN_PERMISO", "Tu puesto no incluye esto. Pídeselo a administración.");
    }
}
