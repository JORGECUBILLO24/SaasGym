package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/**
 * La contraseña es correcta pero la cuenta todavía no confirmó su correo con el código. La web
 * y la app reconocen el 403 de /login y muestran la pantalla para escribir el código.
 */
public class CorreoNoVerificadoException extends ApiException {
    public CorreoNoVerificadoException() {
        super(HttpStatus.FORBIDDEN, "CORREO_NO_VERIFICADO",
                "Confirma tu correo: escribe el código de 6 dígitos que te enviamos.");
    }
}
