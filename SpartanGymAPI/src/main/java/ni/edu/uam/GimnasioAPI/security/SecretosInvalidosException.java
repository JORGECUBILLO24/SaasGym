package ni.edu.uam.GimnasioAPI.security;

import java.util.List;

/** El arranque se detiene porque faltan secretos obligatorios o son demasiado cortos. */
public class SecretosInvalidosException extends IllegalStateException {

    static final String COMO_ARREGLARLO = "En el servidor: define esas variables de entorno con un valor "
            + "aleatorio propio, distinto en cada una, de al menos " + SecretosDeArranque.LARGO_MINIMO
            + " caracteres (por ejemplo con: openssl rand -base64 48; JWT_SECRET tiene que ser Base64). "
            + "En tu equipo, para desarrollo: arranca con SPRING_PROFILES_ACTIVE=local.";

    private final String detalle;

    SecretosInvalidosException(List<String> problemas) {
        this(String.join(" ", problemas));
    }

    private SecretosInvalidosException(String detalle) {
        super(detalle + " " + COMO_ARREGLARLO);
        this.detalle = detalle;
    }

    /** Qué variable falta o es corta, sin las instrucciones. */
    String getDetalle() {
        return detalle;
    }
}
