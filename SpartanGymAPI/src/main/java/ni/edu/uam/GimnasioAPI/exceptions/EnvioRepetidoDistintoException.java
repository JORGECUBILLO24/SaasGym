package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/** La clave de un envío ya guardado llegó con otros datos: no se puede saber qué se quiso hacer. */
public class EnvioRepetidoDistintoException extends ApiException {
    public EnvioRepetidoDistintoException() {
        super(HttpStatus.CONFLICT, "ENVIO_REPETIDO_DISTINTO",
                "Este envío ya se guardó antes con otros datos. Revisa la lista antes de enviarlo de nuevo.");
    }
}
