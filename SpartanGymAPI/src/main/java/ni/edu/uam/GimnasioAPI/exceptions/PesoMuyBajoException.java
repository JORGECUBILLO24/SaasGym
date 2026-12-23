package ni.edu.uam.GimnasioAPI.exceptions;

import ni.edu.uam.GimnasioAPI.util.MetricasCorporales;
import org.springframework.http.HttpStatus;

/**
 * IMC menor de 16: el peso queda registrado, pero no se calcula ninguna meta. Sale como error para que
 * la app ya instalada muestre la recomendación en lugar de pintar números vacíos.
 */
public class PesoMuyBajoException extends ApiException {
    public PesoMuyBajoException() {
        super(HttpStatus.BAD_REQUEST, "PESO_MUY_BAJO",
                "Guardamos tu peso. " + MetricasCorporales.VE_A_UN_PROFESIONAL + " Si escribiste mal el peso, corrígelo.");
    }
}
