package ni.edu.uam.GimnasioAPI.security;

import ni.edu.uam.GimnasioAPI.GimnasioApiApplication;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Arranca la aplicación entera con la configuración REAL (sin la de pruebas, que activa "local"):
 * es lo que pasa en un servidor donde alguien olvida SPRING_PROFILES_ACTIVE.
 */
@ExtendWith(OutputCaptureExtension.class)
class ArranqueSinSecretosTest {

    private static final String JWT_VALIDO = "cHJ1ZWJhLXNvbG8tcGFyYS10ZXN0cy1uby1lcy1yZWFsLTEyMw==";
    private static final String QR_VALIDO = "valor-inventado-solo-para-esta-prueba-de-arranque";

    @BeforeEach
    void sinPerfilEnElEntorno() {
        assumeTrue(System.getenv("SPRING_PROFILES_ACTIVE") == null,
                "Con SPRING_PROFILES_ACTIVE definida no se puede probar que falta");
    }

    private static ConfigurableApplicationContext arrancar(String... extra) {
        List<String> argumentos = new ArrayList<>(List.of(
                "--spring.config.location=classpath:/application.properties",
                "--server.port=0",
                // Ninguna base de verdad: estas pruebas no deben leer ni tocar datos.
                "--spring.datasource.url=jdbc:postgresql://127.0.0.1:1/ninguna",
                "--spring.datasource.hikari.connection-timeout=500",
                "--spring.datasource.hikari.initialization-fail-timeout=-1",
                "--spring.flyway.enabled=false",
                "--spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
                "--app.membresias.revisar-al-arrancar=false"));
        argumentos.addAll(List.of(extra));
        return new SpringApplication(GimnasioApiApplication.class).run(argumentos.toArray(String[]::new));
    }

    @Test
    void sinPerfilYSinSecretos_noArrancaYDiceQueVariablesFaltan(CapturedOutput salida) {
        assertThatThrownBy(() -> arrancar("--jwt.secret=", "--app.qr.secret=").close())
                .hasStackTraceContaining("Falta la variable JWT_SECRET")
                .hasStackTraceContaining("Falta la variable ATTENDANCE_QR_SECRET");

        assertThat(salida)
                .contains("APPLICATION FAILED TO START")
                .contains("Falta la variable JWT_SECRET")
                .contains("Falta la variable ATTENDANCE_QR_SECRET")
                .contains("openssl rand -base64 48")
                .contains("SPRING_PROFILES_ACTIVE=local");
    }

    @Test
    void conSecretosCortos_noArrancaYNoEscribeLosValores(CapturedOutput salida) {
        assertThatThrownBy(() -> arrancar("--jwt.secret=Y29ydG8tanV0", "--app.qr.secret=corto-qr-999").close())
                .hasStackTraceContaining("JWT_SECRET es demasiado corta")
                .hasStackTraceContaining("ATTENDANCE_QR_SECRET es demasiado corta");

        assertThat(salida).doesNotContain("Y29ydG8tanV0").doesNotContain("corto-qr-999");
    }

    @Test
    void sinPerfilPeroConLosDosSecretos_arrancaSinCaerEnLocal() {
        try (ConfigurableApplicationContext contexto =
                     arrancar("--jwt.secret=" + JWT_VALIDO, "--app.qr.secret=" + QR_VALIDO)) {
            assertThat(contexto.getEnvironment().getActiveProfiles()).isEmpty();
        }
    }

    @Test
    void comoEnProduccion_perfilDefaultConLosDosSecretos_arranca() {
        try (ConfigurableApplicationContext contexto = arrancar("--spring.profiles.active=default",
                "--jwt.secret=" + JWT_VALIDO, "--app.qr.secret=" + QR_VALIDO)) {
            assertThat(contexto.isRunning()).isTrue();
        }
    }
}
