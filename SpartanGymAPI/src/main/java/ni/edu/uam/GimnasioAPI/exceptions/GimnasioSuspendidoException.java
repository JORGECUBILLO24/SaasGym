package ni.edu.uam.GimnasioAPI.exceptions;

import org.springframework.http.HttpStatus;

/**
 * El gimnasio está suspendido por falta de pago y quien entra ya demostró quién es. El motivo se le
 * dice solo al dueño.
 *
 * <p>Es un 403 a propósito: con 400 o 401 la app instalada dice «Correo o contraseña incorrectos».
 */
public class GimnasioSuspendidoException extends ApiException {

    public static final String CODIGO_DUENO = "SUSCRIPCION_VENCIDA";
    public static final String MENSAJE_DUENO =
            "La suscripción de tu gimnasio venció y el acceso está suspendido. Renuévala para volver a entrar: tus datos siguen guardados.";
    public static final String CODIGO_GENERAL = "GIMNASIO_NO_DISPONIBLE";
    public static final String MENSAJE_GENERAL =
            "El gimnasio no está disponible en este momento. Consulta con la administración de tu gimnasio.";

    public GimnasioSuspendidoException(boolean esDueno) {
        super(HttpStatus.FORBIDDEN, esDueno ? CODIGO_DUENO : CODIGO_GENERAL, esDueno ? MENSAJE_DUENO : MENSAJE_GENERAL);
    }
}
