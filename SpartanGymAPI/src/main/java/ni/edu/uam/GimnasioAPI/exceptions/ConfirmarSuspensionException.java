package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/**
 * El cambio dejaría a un gimnasio sin servicio en el acto. No se guarda nada: la web pregunta y lo
 * vuelve a mandar con {@code confirmarSuspension}.
 */
public class ConfirmarSuspensionException extends ApiException {
    public ConfirmarSuspensionException() {
        super(HttpStatus.CONFLICT, "CONFIRMAR_SUSPENSION",
                "Con este cambio el gimnasio queda suspendido por falta de pago ahora mismo: nadie podrá entrar. Confírmalo para continuar.");
    }
}
