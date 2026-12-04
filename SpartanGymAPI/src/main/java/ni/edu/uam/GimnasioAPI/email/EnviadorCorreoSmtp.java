package ni.edu.uam.GimnasioAPI.email;

import jakarta.mail.internet.MimeMessage;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

import java.nio.charset.StandardCharsets;

/** SMTP clásico (spring.mail.*). Sirve en local; en Render free los puertos SMTP están bloqueados. */
public class EnviadorCorreoSmtp implements EnviadorCorreo {

    private final JavaMailSender mailSender;
    private final String remitente;

    public EnviadorCorreoSmtp(JavaMailSender mailSender, String remitente) {
        this.mailSender = mailSender;
        this.remitente = remitente == null ? "" : remitente.trim();
    }

    @Override
    public String nombre() {
        return "SMTP";
    }

    @Override
    public boolean estaConfigurado() {
        return mailSender != null && !remitente.isBlank();
    }

    @Override
    public String remitente() {
        return remitente;
    }

    @Override
    public boolean soportaLogoInline() {
        return true;
    }

    @Override
    public void enviar(CorreoSaliente correo) throws Exception {
        MimeMessage mensaje = mailSender.createMimeMessage();
        MimeMessageHelper helper = new MimeMessageHelper(
                mensaje, MimeMessageHelper.MULTIPART_MODE_MIXED_RELATED, StandardCharsets.UTF_8.name());
        helper.setFrom(remitente, correo.remitenteNombre());
        helper.setTo(correo.destinatarios().toArray(String[]::new));
        if (!correo.copiaOculta().isEmpty()) {
            helper.setBcc(correo.copiaOculta().toArray(String[]::new));
        }
        helper.setSubject(correo.asunto());
        helper.setText(correo.textoPlano(), correo.html());
        if (correo.logo() != null && correo.logo().tieneContenido()) {
            helper.addInline(correo.logo().cid(), new ByteArrayResource(correo.logo().contenido()), correo.logo().contentType());
        }
        mailSender.send(mensaje);
    }
}
