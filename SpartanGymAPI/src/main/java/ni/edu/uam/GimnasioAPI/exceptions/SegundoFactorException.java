package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/** La contraseña es correcta, pero falta el código del teléfono o no es el que toca. */
public class SegundoFactorException extends ApiException {

    private final boolean incorrecto;

    private SegundoFactorException(String codigo, String mensaje, boolean incorrecto) {
        super(HttpStatus.FORBIDDEN, codigo, mensaje);
        this.incorrecto = incorrecto;
    }

    public static SegundoFactorException falta() {
        return new SegundoFactorException("FALTA_CODIGO", "Escribe el código de tu aplicación de autenticación.", false);
    }

    public static SegundoFactorException incorrecto() {
        return new SegundoFactorException("CODIGO_INCORRECTO",
                "Ese código no es correcto o ya se usó. Espera al siguiente y escríbelo.", true);
    }

    public boolean esIncorrecto() {
        return incorrecto;
    }
}
