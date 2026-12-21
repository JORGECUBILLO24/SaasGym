package ni.edu.uam.GimnasioAPI.security;

import jakarta.servlet.http.HttpServletRequest;
import ni.edu.uam.GimnasioAPI.exceptions.DemasiadosIntentosException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * Límite de intentos por ventana deslizante. Los contadores se guardan en PostgreSQL para
 * sobrevivir reinicios y compartirse entre instancias. Las claves se guardan como hashes, no
 * como correos o direcciones IP en texto claro.
 *
 * Nunca bloquea una cuenta para siempre: solo hace esperar unos minutos, así un atacante no
 * puede dejar fuera a un socio a propósito por más que eso.
 *
 * IP del cliente: la API está detrás del proxy de Render (y el web pasa además por Vercel). Se
 * toma la ÚLTIMA dirección de X-Forwarded-For, que es la que agrega el proxy de Render y no la
 * puede inventar el cliente. Los usuarios del web comparten la IP de salida de Vercel, por eso
 * el límite por IP es amplio y la protección fina va por correo.
 */
@Component
public class LimitadorIntentos {

    public record Regla(int maximo, long ventanaSegundos) {}

    /** Fallos de contraseña por cuenta: 8 en 15 minutos y hay que esperar. */
    public static final Regla FALLOS_DE_PASSWORD = new Regla(8, 15 * 60);

    private final AlmacenIntentosRateLimit almacen;

    @Value("${app.rate-limit.habilitado:true}")
    private boolean habilitado = true;

    public LimitadorIntentos(AlmacenIntentosRateLimit almacen) {
        this.almacen = almacen;
    }

    void setHabilitado(boolean habilitado) {
        this.habilitado = habilitado;
    }

    /** Cuenta un intento y falla si con él se pasa del máximo en la ventana. */
    public void registrar(String clave, Regla regla) {
        if (!habilitado || clave == null) {
            return;
        }
        almacen.registrar(hashClave(clave), regla);
    }

    /** Falla si la clave ya agotó sus intentos, sin contar uno nuevo. */
    public void verificar(String clave, Regla regla) {
        if (!habilitado || clave == null) {
            return;
        }
        almacen.verificar(hashClave(clave), regla);
    }

    /** Un login correcto borra los fallos acumulados de esa cuenta. */
    public void reiniciar(String clave) {
        if (clave != null) {
            almacen.reiniciar(hashClave(clave));
        }
    }

    public static String ipCliente(HttpServletRequest request) {
        if (request == null) {
            return "desconocida";
        }
        String reenviado = request.getHeader("X-Forwarded-For");
        if (reenviado != null && !reenviado.isBlank()) {
            String[] saltos = reenviado.split(",");
            String ultimo = saltos[saltos.length - 1].trim();
            if (!ultimo.isEmpty()) {
                return ultimo;
            }
        }
        return request.getRemoteAddr() == null ? "desconocida" : request.getRemoteAddr();
    }

    public static String normalizarEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    private static String hashClave(String clave) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(clave.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no está disponible", e);
        }
    }
}
