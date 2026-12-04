package ni.edu.uam.GimnasioAPI.email;

import org.junit.jupiter.api.Test;
import org.springframework.mail.javamail.JavaMailSender;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

/** Cambiar de proveedor de correo es solo cambiar MAIL_PROVIDER (y su clave) en Render. */
class ConfiguracionCorreoTest {

    private final JavaMailSender smtp = mock(JavaMailSender.class);

    private EnviadorCorreo crear(String proveedor) {
        return ConfiguracionCorreo.crear(proveedor, smtp, "avisos@gimnasio.test", "clave",
                "https://brevo.invalid", "https://resend.invalid");
    }

    @Test
    void cadaValorDeMailProviderEligeSuTransporte() {
        assertThat(crear("brevo")).isInstanceOf(EnviadorCorreoBrevo.class);
        assertThat(crear(" Resend ")).isInstanceOf(EnviadorCorreoResend.class);
        assertThat(crear("smtp")).isInstanceOf(EnviadorCorreoSmtp.class);
    }

    @Test
    void sinMailProvider_siguePorSmtpComoAntes() {
        assertThat(crear("")).isInstanceOf(EnviadorCorreoSmtp.class);
        assertThat(crear(null)).isInstanceOf(EnviadorCorreoSmtp.class);
    }

    @Test
    void smtpSinServidorDeCorreo_quedaSinConfigurarEnVezDeFallar() {
        EnviadorCorreo enviador = ConfiguracionCorreo.crear("smtp", null, "avisos@gimnasio.test", "", "", "");
        assertThat(enviador.estaConfigurado()).isFalse();
    }

    @Test
    void unProveedorMalEscrito_detieneElArranqueConUnMensajeClaro() {
        assertThatThrownBy(() -> crear("sendgrid"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MAIL_PROVIDER='sendgrid'")
                .hasMessageContaining("smtp, brevo o resend");
    }
}
