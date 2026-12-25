package ni.edu.uam.GimnasioAPI.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import tools.jackson.databind.ObjectMapper;

import java.util.Locale;

/**
 * Elige el transporte de correo con MAIL_PROVIDER:
 * <ul>
 *   <li>{@code smtp} (por defecto): spring.mail.* — para desarrollo local.</li>
 *   <li>{@code brevo}: API HTTP de Brevo, con MAIL_API_KEY.</li>
 *   <li>{@code resend}: API HTTP de Resend, con MAIL_API_KEY y un dominio verificado.</li>
 * </ul>
 * En todos los casos el remitente es MAIL_FROM. Cambiar de proveedor es cambiar variables.
 */
@Slf4j
@Configuration
public class ConfiguracionCorreo {

    private static final long PAUSA_MS = 2000;

    @Bean
    public EnviadorConReintentos enviadorCorreo(
            ObjectProvider<JavaMailSender> mailSender,
            JdbcTemplate jdbc,
            ObjectMapper json,
            @Value("${app.mail.proveedor:smtp}") String proveedor,
            @Value("${app.mail.from:}") String remitente,
            @Value("${app.mail.api-key:}") String apiKey,
            @Value("${app.mail.brevo.api-url:" + EnviadorCorreoBrevo.URL_POR_DEFECTO + "}") String urlBrevo,
            @Value("${app.mail.resend.api-url:" + EnviadorCorreoResend.URL_POR_DEFECTO + "}") String urlResend
    ) {
        EnviadorCorreo enviador = crear(proveedor, mailSender.getIfAvailable(), remitente, apiKey, urlBrevo, urlResend);
        if (enviador.estaConfigurado()) {
            log.info("Transporte de correo activo: {} (remitente: {})", enviador.nombre(), enviador.remitente());
        } else {
            log.warn("Transporte de correo {} no configurado (falta MAIL_FROM o MAIL_API_KEY): no se enviarán correos.",
                    enviador.nombre());
        }
        return new EnviadorConReintentos(enviador, jdbc, json, PAUSA_MS);
    }

    static EnviadorCorreo crear(String proveedor, JavaMailSender mailSender, String remitente, String apiKey,
                                String urlBrevo, String urlResend) {
        String elegido = proveedor == null ? "smtp" : proveedor.trim().toLowerCase(Locale.ROOT);
        return switch (elegido) {
            case "brevo" -> new EnviadorCorreoBrevo(urlBrevo, apiKey, remitente);
            case "resend" -> new EnviadorCorreoResend(urlResend, apiKey, remitente);
            case "smtp", "" -> new EnviadorCorreoSmtp(mailSender, remitente);
            default -> throw new IllegalStateException(
                    "MAIL_PROVIDER='" + proveedor + "' no es válido: usa smtp, brevo o resend.");
        };
    }
}
