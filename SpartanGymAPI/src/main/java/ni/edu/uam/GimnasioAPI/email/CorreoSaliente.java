package ni.edu.uam.GimnasioAPI.email;

import java.util.List;

/**
 * Correo ya armado y listo para enviar, sin importar el transporte (SMTP o API HTTP).
 * NotificacionService arma el contenido; el {@link EnviadorCorreo} solo lo despacha.
 *
 * @param remitenteNombre nombre visible del remitente (el del gimnasio); la dirección la pone el transporte
 * @param copiaOculta     destinatarios en copia oculta (avisos globales); puede estar vacía
 * @param logo            logo incrustado por CID, o null si el HTML no lo referencia
 *
 * Antiphishing: el nombre del gimnasio y el asunto los escribe cada gimnasio, así que se limpian
 * acá, una sola vez para todos los transportes. Un nombre como {@code soporte@banco.com} haría
 * que el correo pareciera venir de otra dirección, y un salto de línea en el asunto podría
 * colar encabezados.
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
        remitenteNombre = nombreVisible(remitenteNombre);
        asunto = unaLinea(asunto);
        destinatarios = destinatarios == null ? List.of() : List.copyOf(destinatarios);
        copiaOculta = copiaOculta == null ? List.of() : List.copyOf(copiaOculta);
    }

    /** Sin comillas, ángulos, arrobas ni saltos de línea: no puede imitar una dirección de correo. */
    static String nombreVisible(String nombre) {
        String limpio = unaLinea(nombre == null ? "" : nombre.replaceAll("[\"<>@]", " "));
        return limpio.isBlank() ? "Gimnasio" : limpio;
    }

    private static String unaLinea(String texto) {
        return texto == null ? "" : texto.replaceAll("[\\p{Cntrl}\\s]+", " ").trim();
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
