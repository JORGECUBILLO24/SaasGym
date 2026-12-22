package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/**
 * El cambio dejaría a un gimnasio sin servicio en el acto. No se guarda nada: la web pregunta y lo
 * vuelve a mandar con {@code confirmarSuspension}.
 */
public class ConfirmarSuspensionException extends ApiException {
    private static final String AVISO =
            "Con este cambio el gimnasio queda suspendido por falta de pago ahora mismo: nadie podrá entrar.";

    /** @param alAnular quien anula suele estar corrigiendo un pago: en el otro orden no hay corte */
    public ConfirmarSuspensionException(boolean alAnular) {
        super(HttpStatus.CONFLICT, "CONFIRMAR_SUSPENSION",
                AVISO + (alAnular ? " Si estás corrigiendo un pago, registra primero el correcto y después anula este." : "")
                        + " Confírmalo para continuar.");
    }
}
