package ni.edu.uam.GimnasioAPI.email;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * API de Resend: POST /emails con Authorization: Bearer. Exige un dominio verificado en Resend
 * para el remitente (MAIL_FROM); sin él solo entrega a la dirección dueña de la cuenta.
 */
public class EnviadorCorreoResend extends EnviadorCorreoHttp {

    public static final String URL_POR_DEFECTO = "https://api.resend.com/emails";

    public EnviadorCorreoResend(String apiUrl, String apiKey, String remitente) {
        super(apiUrl, apiKey, remitente);
    }

    @Override
    public String nombre() {
        return "Resend (API HTTP)";
    }

    /** Resend incrusta imágenes con content_id en el adjunto y src="cid:..." en el HTML. */
    @Override
    public boolean soportaLogoInline() {
        return true;
    }

    @Override
    protected Map.Entry<String, String> autenticacion() {
        return Map.entry("Authorization", "Bearer " + apiKey);
    }

    @Override
    Map<String, Object> construirPayload(CorreoSaliente correo) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("from", "\"" + nombreVisible(correo.remitenteNombre()) + "\" <" + remitente + ">");
        payload.put("to", correo.destinatarios());
        if (!correo.copiaOculta().isEmpty()) {
            payload.put("bcc", correo.copiaOculta());
        }
        payload.put("subject", correo.asunto());
        payload.put("html", correo.html());
        if (correo.textoPlano() != null && !correo.textoPlano().isBlank()) {
            payload.put("text", correo.textoPlano());
        }
        if (correo.logo() != null && correo.logo().tieneContenido()) {
            payload.put("attachments", List.of(Map.of(
                    "filename", correo.logo().nombreArchivo(),
                    "content", Base64.getEncoder().encodeToString(correo.logo().contenido()),
                    "content_id", correo.logo().cid()
            )));
        }
        return payload;
    }
}
