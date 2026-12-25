package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/** El plan del socio no incluye esta función, o no tiene un plan vigente. */
public class PlanSinFuncionException extends ApiException {
    public PlanSinFuncionException(String mensaje) {
        super(HttpStatus.FORBIDDEN, "PLAN_SIN_FUNCION", mensaje);
    }
}
