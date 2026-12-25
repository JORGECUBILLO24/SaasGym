package ni.edu.uam.GimnasioAPI.exceptions;

import ni.edu.uam.GimnasioAPI.util.ModuloPlan;
import org.springframework.http.HttpStatus;

/** El plan del gimnasio no incluye esa parte. */
public class FueraDelPlanException extends ApiException {

    public FueraDelPlanException(ModuloPlan modulo) {
        super(HttpStatus.FORBIDDEN, "FUERA_DEL_PLAN", modulo.nombre() + " no viene en el plan de este gimnasio.");
    }
}
