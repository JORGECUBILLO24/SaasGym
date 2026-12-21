package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/**
 * El celular quiere subir series de una persona con la sesión de otra. No se guarda nada: la app
 * las conserva hasta que entre su dueño.
 */
public class SesionDeOtroSocioException extends ApiException {
    public SesionDeOtroSocioException() {
        super(HttpStatus.FORBIDDEN, "SESION_DE_OTRO_SOCIO",
                "Estas series son de otra cuenta. Inicia sesión con ella para subirlas.");
    }
}
