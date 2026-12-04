package ni.edu.uam.GimnasioAPI.email;

import java.util.List;

/**
 * Correo ya armado y listo para enviar, sin importar el transporte (SMTP o API HTTP).
 * NotificacionService arma el contenido; el {@link EnviadorCorreo} solo lo despacha.
 *
 * @param remitenteNombre nombre visible del remitente (el del gimnasio); la dirección la pone el transporte
 * @param copiaOculta     destinatarios en copia oculta (avisos globales); puede estar vacía
 * @param logo            logo incrustado por CID, o null si el HTML no lo referencia
 */
public record CorreoSaliente(
        String remitenteNombre,
        List<String> destinatarios,
        List<String> copiaOculta,
        String asunto,
        String textoPlano,
        String html,
        LogoInline logo
) {
    public CorreoSaliente {
        destinatarios = destinatarios == null ? List.of() : List.copyOf(destinatarios);
        copiaOculta = copiaOculta == null ? List.of() : List.copyOf(copiaOculta);
    }

    /** Imagen incrustada en el cuerpo (src="cid:..."). Solo la usan los transportes que la soportan. */
    public record LogoInline(String cid, String contentType, byte[] contenido) {
        public boolean tieneContenido() {
            return cid != null && !cid.isBlank()
                    && contentType != null && !contentType.isBlank()
                    && contenido != null && contenido.length > 0;
        }

        /** Nombre de archivo con la extensión del tipo (logo.png, logo.jpeg...). */
        public String nombreArchivo() {
            String subtipo = contentType == null ? "" : contentType.substring(contentType.indexOf('/') + 1);
            String extension = subtipo.replaceAll("[^a-zA-Z0-9]", "");
            return "logo." + (extension.isBlank() ? "png" : extension);
        }
    }
}
