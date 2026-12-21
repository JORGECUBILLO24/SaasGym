package ni.edu.uam.GimnasioAPI.email;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.JavaMailSenderImpl;

import static org.assertj.core.api.Assertions.assertThat;

/** Sin tiempos límite, JavaMail espera para siempre a un servidor SMTP que no contesta. */
@SpringBootTest
class CorreoSmtpTiemposLimiteTest {

    @Autowired private JavaMailSender mailSender;

    @Test
    void elEnvioSmtpTieneTiemposLimite() {
        assertThat(((JavaMailSenderImpl) mailSender).getJavaMailProperties())
                .containsEntry("mail.smtp.connectiontimeout", "5000")
                .containsEntry("mail.smtp.timeout", "15000")
                .containsEntry("mail.smtp.writetimeout", "15000");
    }
}
