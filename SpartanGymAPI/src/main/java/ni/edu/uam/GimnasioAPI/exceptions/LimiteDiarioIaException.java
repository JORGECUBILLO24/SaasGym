package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/** El socio ya usó los análisis con IA de hoy: protege la cuota (gratis o pagada) del proveedor. */
public class LimiteDiarioIaException extends ApiException {

    public LimiteDiarioIaException(int limite) {
        super(HttpStatus.TOO_MANY_REQUESTS, "LIMITE_DIARIO_IA",
                "Ya hiciste " + limite + " análisis con IA hoy. Vuelve a intentarlo mañana.");
    }
}
