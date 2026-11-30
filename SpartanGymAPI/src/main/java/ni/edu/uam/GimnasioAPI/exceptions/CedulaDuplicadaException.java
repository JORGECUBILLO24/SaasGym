package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

public class CedulaDuplicadaException extends ApiException {
    public CedulaDuplicadaException() {
        super(HttpStatus.CONFLICT, "CEDULA_DUPLICADA", "Ya existe un socio registrado con esa cédula.");
    }
}
