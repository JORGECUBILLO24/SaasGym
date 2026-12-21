package ni.edu.uam.GimnasioAPI.security;

import org.springframework.boot.diagnostics.AbstractFailureAnalyzer;
import org.springframework.boot.diagnostics.FailureAnalysis;

/**
 * Muestra el fallo como "APPLICATION FAILED TO START" con descripción y solución, sin la traza.
 * Registrado en META-INF/spring.factories.
 */
public class AnalizadorSecretosInvalidos extends AbstractFailureAnalyzer<SecretosInvalidosException> {

    @Override
    protected FailureAnalysis analyze(Throwable rootFailure, SecretosInvalidosException cause) {
        return new FailureAnalysis(cause.getDetalle(), SecretosInvalidosException.COMO_ARREGLARLO, cause);
    }
}
