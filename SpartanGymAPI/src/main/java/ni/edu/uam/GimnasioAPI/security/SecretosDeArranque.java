package ni.edu.uam.GimnasioAPI.security;

import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.io.DecodingException;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.util.PlaceholderResolutionException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Fuera del perfil "local" la API no arranca sin JWT_SECRET (Base64 de al menos
 * {@value #BYTES_MINIMOS_JWT} bytes) y ATTENDANCE_QR_SECRET (al menos {@value #CARACTERES_MINIMOS_QR}
 * caracteres).
 *
 * <p>Se comprueba antes de crear cualquier componente (base de datos, Flyway...): así el motivo es
 * lo primero que sale en el log y se avisa de las dos variables a la vez. JwtService y
 * AsistenciaService ponen las claves de desarrollo cuando el perfil es "local".
 */
@Configuration(proxyBeanMethods = false)
public class SecretosDeArranque {

    /** Con menos, JJWT se niega a firmar. Son bytes, no caracteres: 32 caracteres en Base64 dan solo 24. */
    static final int BYTES_MINIMOS_JWT = 32;
    static final int CARACTERES_MINIMOS_QR = 32;

    @Bean
    static BeanFactoryPostProcessor validadorDeSecretos(Environment environment) {
        return fabrica -> exigir(environment);
    }

    static void exigir(Environment environment) {
        if (Arrays.asList(environment.getActiveProfiles()).contains("local")) {
            return;
        }
        List<String> problemas = new ArrayList<>();
        revisarJwt(environment, problemas);
        revisarQr(environment, problemas);
        if (!problemas.isEmpty()) {
            throw new SecretosInvalidosException(problemas);
        }
    }

    // Los mensajes nombran la variable, nunca su valor: esto termina en los logs del servidor.
    // Van sin tildes a propósito: en algunas consolas (Windows) salen ilegibles.
    private static void revisarJwt(Environment environment, List<String> problemas) {
        try {
            String valor = environment.getProperty("jwt.secret");
            if (valor == null || valor.isBlank()) {
                problemas.add("Falta la variable JWT_SECRET.");
                return;
            }
            // El mismo decodificador que JwtService. El de Java es más estricto: rechazaría claves con las
            // que sí se puede entrar, por ejemplo una pegada con un salto de línea al final.
            if (Decoders.BASE64.decode(valor).length < BYTES_MINIMOS_JWT) {
                problemas.add("JWT_SECRET es demasiado corta: decodificada de Base64 debe tener al menos "
                        + BYTES_MINIMOS_JWT + " bytes.");
            }
        } catch (DecodingException | PlaceholderResolutionException e) {
            // Sin el detalle de la excepción, que trae parte del valor. La segunda sale si lleva un ${...}.
            problemas.add("JWT_SECRET no es Base64 valido.");
        }
    }

    private static void revisarQr(Environment environment, List<String> problemas) {
        String valor = environment.getProperty("app.qr.secret");
        if (valor == null || valor.isBlank()) {
            problemas.add("Falta la variable ATTENDANCE_QR_SECRET.");
        } else if (valor.length() < CARACTERES_MINIMOS_QR) {
            problemas.add("ATTENDANCE_QR_SECRET es demasiado corta: debe tener al menos "
                    + CARACTERES_MINIMOS_QR + " caracteres.");
        }
    }
}
