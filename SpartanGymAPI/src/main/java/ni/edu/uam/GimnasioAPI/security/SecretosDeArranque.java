package ni.edu.uam.GimnasioAPI.security;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Fuera del perfil "local" la API no arranca sin JWT_SECRET y ATTENDANCE_QR_SECRET de al menos
 * {@value #LARGO_MINIMO} caracteres.
 *
 * <p>Se comprueba antes de crear cualquier componente (base de datos, Flyway...): así el motivo es
 * lo primero que sale en el log y se avisa de las dos variables a la vez. JwtService y
 * AsistenciaService ponen las claves de desarrollo cuando el perfil es "local".
 */
@Configuration(proxyBeanMethods = false)
public class SecretosDeArranque {

    static final int LARGO_MINIMO = 32;

    @Bean
    static BeanFactoryPostProcessor validadorDeSecretos(Environment environment) {
        return fabrica -> exigir(environment);
    }

    static void exigir(Environment environment) {
        if (Arrays.asList(environment.getActiveProfiles()).contains("local")) {
            return;
        }
        List<String> problemas = new ArrayList<>();
        revisar(environment, "jwt.secret", "JWT_SECRET", problemas);
        revisar(environment, "app.qr.secret", "ATTENDANCE_QR_SECRET", problemas);
        if (!problemas.isEmpty()) {
            throw new SecretosInvalidosException(problemas);
        }
    }

    // Los mensajes nombran la variable, nunca su valor: esto termina en los logs del servidor.
    // Van sin tildes a propósito: en algunas consolas (Windows) salen ilegibles.
    private static void revisar(Environment environment, String propiedad, String variable, List<String> problemas) {
        String valor = environment.getProperty(propiedad);
        if (valor == null || valor.isBlank()) {
            problemas.add("Falta la variable " + variable + ".");
        } else if (valor.length() < LARGO_MINIMO) {
            problemas.add(variable + " es demasiado corta: debe tener al menos " + LARGO_MINIMO + " caracteres.");
        }
    }
}
