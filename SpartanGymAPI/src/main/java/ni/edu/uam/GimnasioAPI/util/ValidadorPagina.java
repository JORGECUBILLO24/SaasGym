package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto.Foto;
import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto.Mostrar;
import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto.Pagina;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lo que un gimnasio puede poner en su página pública: textos sin HTML, enlaces https y fotos de verdad.
 * Devuelve la página limpia, que es la que se guarda.
 */
public final class ValidadorPagina {

    public static final int MAXIMO_FOTOS = 6;
    private static final int MAXIMO_TITULO = 80;
    private static final int MAXIMO_DESCRIPCION = 300;
    private static final int MAXIMO_NOMBRE_FOTO = 40;
    private static final int MAXIMO_ENLACE = 500;
    /** En caracteres de data URL: unos 660 KB la principal y 450 KB cada una de la galería. */
    private static final int MAXIMO_FOTO_PRINCIPAL = 900_000;
    private static final int MAXIMO_FOTO_GALERIA = 600_000;

    private ValidadorPagina() {
    }

    public static Pagina validar(Pagina pagina) {
        if (pagina == null || pagina.estilo() == null) {
            throw new ReglaNegocioException("Elige un estilo para la página.");
        }
        return new Pagina(
                pagina.estilo(),
                texto(pagina.titulo(), "título", MAXIMO_TITULO),
                texto(pagina.descripcion(), "descripción", MAXIMO_DESCRIPCION),
                whatsapp(pagina.whatsapp()),
                enlace(pagina.facebook(), "Facebook", "facebook.com", "fb.com", "fb.me"),
                enlace(pagina.instagram(), "Instagram", "instagram.com"),
                enlace(pagina.mapa(), "el mapa"),
                mostrar(pagina.mostrar()),
                pagina.planesOcultos() == null ? List.of() : pagina.planesOcultos().stream().distinct().toList(),
                imagen(pagina.fotoPrincipal(), MAXIMO_FOTO_PRINCIPAL),
                galeria(pagina.galeria()));
    }

    private static String texto(String valor, String campo, int maximo) {
        String limpio = valor == null ? "" : valor.replaceAll("[\\s\\p{Cntrl}]+", " ").trim();
        if (limpio.length() > maximo) {
            throw new ReglaNegocioException("El campo " + campo + " admite hasta " + maximo + " caracteres.");
        }
        if (limpio.indexOf('<') >= 0 || limpio.indexOf('>') >= 0) {
            throw new ReglaNegocioException("El campo " + campo + " es solo texto: quita los signos < y >.");
        }
        return limpio;
    }

    /** Los dígitos con el código del país, como los pide wa.me. Ocho dígitos son un número de Nicaragua. */
    private static String whatsapp(String valor) {
        String limpio = valor == null ? "" : valor.trim();
        if (limpio.isEmpty()) {
            return "";
        }
        String digitos = limpio.replaceAll("[\\s()+.-]", "");
        if (!digitos.matches("[0-9]{8,15}")) {
            throw new ReglaNegocioException("El WhatsApp debe ser un número de teléfono.");
        }
        return digitos.length() == 8 ? "505" + digitos : digitos;
    }

    private static String enlace(String valor, String cual, String... sitios) {
        String limpio = valor == null ? "" : valor.trim();
        if (limpio.isEmpty()) {
            return "";
        }
        if (limpio.length() <= MAXIMO_ENLACE && !limpio.matches(".*[<>\"'\\s].*")) {
            try {
                URI uri = URI.create(limpio);
                if ("https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null
                        && esDe(uri.getHost().toLowerCase(Locale.ROOT), sitios)) {
                    return limpio;
                }
            } catch (IllegalArgumentException e) {
                // Cae en el mensaje de abajo.
            }
        }
        throw new ReglaNegocioException("El enlace de " + cual + " no es válido: cópialo entero, empieza con https://"
                + (sitios.length > 0 ? " y es de " + sitios[0] : "") + ".");
    }

    private static boolean esDe(String host, String... sitios) {
        if (sitios.length == 0) {
            return true;
        }
        for (String sitio : sitios) {
            if (host.equals(sitio) || host.endsWith("." + sitio)) {
                return true;
            }
        }
        return false;
    }

    private static Mostrar mostrar(Mostrar pedido) {
        return pedido == null ? new Mostrar(true, true, true, true, true) : new Mostrar(
                !Boolean.FALSE.equals(pedido.planes()), !Boolean.FALSE.equals(pedido.horario()),
                !Boolean.FALSE.equals(pedido.sucursales()), !Boolean.FALSE.equals(pedido.galeria()),
                !Boolean.FALSE.equals(pedido.contacto()));
    }

    private static List<Foto> galeria(List<Foto> fotos) {
        if (fotos == null) {
            return List.of();
        }
        if (fotos.size() > MAXIMO_FOTOS) {
            throw new ReglaNegocioException("La galería admite hasta " + MAXIMO_FOTOS + " fotos.");
        }
        List<Foto> limpias = new ArrayList<>();
        for (Foto foto : fotos) {
            String nombre = foto == null ? "" : texto(foto.nombre(), "nombre de la foto", MAXIMO_NOMBRE_FOTO);
            String imagen = foto == null ? null : imagen(foto.imagen(), MAXIMO_FOTO_GALERIA);
            if (nombre.isEmpty() || imagen == null) {
                throw new ReglaNegocioException("Cada foto de la galería lleva su imagen y su nombre.");
            }
            limpias.add(new Foto(nombre, imagen));
        }
        return limpias;
    }

    /** Solo archivos subidos: una dirección de otro sitio podría cambiar de contenido después de publicada. */
    private static String imagen(String valor, int maximo) {
        return valor == null || valor.isBlank() ? null : FotoPerfilValidator.validar(valor.trim(), maximo);
    }
}
