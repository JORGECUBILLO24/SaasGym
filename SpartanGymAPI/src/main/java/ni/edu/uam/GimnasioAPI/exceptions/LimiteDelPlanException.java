package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/** El gimnasio ya usa todo lo que su plan le da. */
public class LimiteDelPlanException extends ApiException {

    public LimiteDelPlanException(String mensaje) {
        super(HttpStatus.CONFLICT, "LIMITE_DEL_PLAN", mensaje);
    }
}
