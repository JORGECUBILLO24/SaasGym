package ni.edu.uam.GimnasioAPI.ia;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;

import java.util.Base64;
import java.util.Locale;
import java.util.Set;

/**
 * Foto que llega del teléfono para que la analice la IA. Solo vive en memoria durante la
 * petición: no se guarda en la base ni en disco, y nunca se escribe en el log.
 */
public record ImagenAnalisis(String tipo, byte[] bytes) {

    /** El teléfono la reduce a ~1024 px antes de enviarla; 4 MB deja margen de sobra. */
    public static final int MAXIMO_BYTES = 4 * 1024 * 1024;
    private static final Set<String> TIPOS = Set.of("image/jpeg", "image/png", "image/webp");

    /** Acepta un data URL ("data:image/jpeg;base64,...") y comprueba que sea una imagen de verdad. */
    public static ImagenAnalisis desdeDataUrl(String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) {
            throw new ReglaNegocioException("Falta la foto.");
        }
        String valor = dataUrl.trim();
        int coma = valor.indexOf(',');
        if (!valor.startsWith("data:") || coma < 0 || !valor.substring(0, coma).endsWith(";base64")) {
            throw new ReglaNegocioException("La foto no tiene un formato válido.");
        }
        String tipo = valor.substring("data:".length(), valor.indexOf(';')).toLowerCase(Locale.ROOT);
        if (!TIPOS.contains(tipo)) {
            throw new ReglaNegocioException("La foto debe ser JPG, PNG o WebP.");
        }
        // Base64 ocupa 4/3 del tamaño real: se rechaza antes de decodificar algo enorme.
        if ((long) (valor.length() - coma - 1) * 3 / 4 > MAXIMO_BYTES) {
            throw new ReglaNegocioException("La foto es demasiado grande (máximo 4 MB).");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(valor.substring(coma + 1));
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("La foto no tiene un formato válido.");
        }
        if (bytes.length == 0 || bytes.length > MAXIMO_BYTES || !coincideConElTipo(tipo, bytes)) {
            throw new ReglaNegocioException("La foto está dañada o no es una imagen.");
        }
        return new ImagenAnalisis(tipo, bytes);
    }

    public String comoDataUrl() {
        return "data:" + tipo + ";base64," + Base64.getEncoder().encodeToString(bytes);
    }

    /** Firma de los primeros bytes: evita mandar a la IA cualquier archivo renombrado. */
    private static boolean coincideConElTipo(String tipo, byte[] b) {
        return switch (tipo) {
            case "image/jpeg" -> b.length > 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF;
            case "image/png" -> b.length > 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G';
            case "image/webp" -> b.length > 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                    && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P';
            default -> false;
        };
    }

    @Override
    public String toString() {
        // Que nunca termine en un log por accidente.
        return "ImagenAnalisis[" + tipo + ", " + bytes.length + " bytes]";
    }
}
