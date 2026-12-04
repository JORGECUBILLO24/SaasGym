package ni.edu.uam.GimnasioAPI.email;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** API transaccional de Brevo: POST /v3/smtp/email con el encabezado api-key. */
public class EnviadorCorreoBrevo extends EnviadorCorreoHttp {

    public static final String URL_POR_DEFECTO = "https://api.brevo.com/v3/smtp/email";

    public EnviadorCorreoBrevo(String apiUrl, String apiKey, String remitente) {
        super(apiUrl, apiKey, remitente);
    }

    @Override
    public String nombre() {
        return "Brevo (API HTTP)";
    }

    /** La API de Brevo maneja adjuntos, no imágenes incrustadas por CID: se usa el encabezado de texto. */
    @Override
    public boolean soportaLogoInline() {
        return false;
    }

    @Override
    protected Map.Entry<String, String> autenticacion() {
        return Map.entry("api-key", apiKey);
    }

    @Override
    Map<String, Object> construirPayload(CorreoSaliente correo) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("sender", Map.of("name", nombreVisible(correo.remitenteNombre()), "email", remitente));
        payload.put("to", direcciones(correo.destinatarios()));
        if (!correo.copiaOculta().isEmpty()) {
            payload.put("bcc", direcciones(correo.copiaOculta()));
        }
        payload.put("subject", correo.asunto());
        payload.put("htmlContent", correo.html());
        if (correo.textoPlano() != null && !correo.textoPlano().isBlank()) {
            payload.put("textContent", correo.textoPlano());
        }
        return payload;
    }

    private static List<Map<String, String>> direcciones(List<String> correos) {
        return correos.stream().map(correo -> Map.of("email", correo)).toList();
    }
}
