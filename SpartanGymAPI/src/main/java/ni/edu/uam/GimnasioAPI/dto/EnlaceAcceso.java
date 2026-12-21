package ni.edu.uam.GimnasioAPI.dto;

import java.time.Instant;

/** Enlace de un solo uso para que un administrador elija su contraseña. Se muestra una vez y no se guarda. */
public record EnlaceAcceso(String enlace, Instant vence) {

    /** Quien lo tenga entra a la cuenta: que no termine en un log por imprimir el objeto. */
    @Override
    public String toString() {
        return "EnlaceAcceso[vence=" + vence + "]";
    }
}
