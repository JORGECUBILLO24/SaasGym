package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;

import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Valida la configuración del gimnasio antes de guardarla. Antes se guardaba cualquier clave con
 * cualquier valor y de cualquier tamaño: un logo podía ser un SVG con script, una URL de otro
 * sitio (que se mostraba en la web, la app y los correos, útil para suplantar al gimnasio) o un
 * texto de varios MB.
 *
 * Solo se revisan los valores que cambian: una configuración vieja que no pase estas reglas se
 * puede seguir guardando mientras no se toquen esos campos.
 */
public final class ValidadorConfiguracion {

    /** Imágenes de marca: data URL real (PNG, JPG, WEBP o GIF), https o una ruta de la API. */
    static final Set<String> CLAVES_IMAGEN = Set.of("appLogo", "logoPrincipal", "logoAcceso", "fondoLogin");
    static final Set<String> CLAVES_COLOR = Set.of("accentColor", "accentHoverColor", "accentSoftColor");

    private static final int MAXIMO_IMAGEN = 3_000_000;
    private static final int MAXIMO_TEXTO = 500;
    /** Lo que admite gimnasios.nombre_comercial, donde también se guarda. */
    private static final int MAXIMO_NOMBRE = 150;
    private static final int MAXIMO_CLAVES = 80;
    private static final int MAXIMO_CLAVE = 60;
    private static final Pattern COLOR_HEX = Pattern.compile("^#[0-9a-fA-F]{6}$");
    private static final Pattern CLAVE = Pattern.compile("^[A-Za-z][A-Za-z0-9_]*$");
    private static final Pattern RUTA_API = Pattern.compile("^/imagenes/[A-Za-z0-9_.-]+\\.(webp|png|jpg|jpeg|svg)$");

    private ValidadorConfiguracion() {
    }

    public static void validar(Map<String, Object> nueva, Map<String, Object> actual) {
        if (nueva == null) {
            return;
        }
        if (nueva.size() > MAXIMO_CLAVES) {
            throw new ReglaNegocioException("La configuración tiene demasiados campos.");
        }
        nueva.forEach((clave, valor) -> {
            if (clave == null || clave.length() > MAXIMO_CLAVE || !CLAVE.matcher(clave).matches()) {
                throw new ReglaNegocioException("La configuración tiene un campo con un nombre no válido.");
            }
            if (actual != null && Objects.equals(actual.get(clave), valor)) {
                return;
            }
            validarValor(clave, valor);
        });
    }

    private static void validarValor(String clave, Object valor) {
        if ("currency".equals(clave)) {
            if (!(valor instanceof String moneda) || (!"NIO".equals(moneda) && !"USD".equals(moneda))) {
                throw new ReglaNegocioException("La moneda debe ser NIO o USD.");
            }
            return;
        }
        if ("gymName".equals(clave)) {
            validarNombre(valor);
            return;
        }
        if (valor == null || valor instanceof Boolean || valor instanceof Number) {
            return;
        }
        if (!(valor instanceof String texto)) {
            // Listas u objetos (preferencias de la interfaz): se aceptan, pero con tope de tamaño.
            if (CLAVES_IMAGEN.contains(clave) || CLAVES_COLOR.contains(clave) || String.valueOf(valor).length() > MAXIMO_TEXTO * 10) {
                throw new ReglaNegocioException("El campo " + clave + " no tiene un valor válido.");
            }
            return;
        }
        if (CLAVES_IMAGEN.contains(clave)) {
            validarImagen(clave, texto.trim());
            return;
        }
        if (CLAVES_COLOR.contains(clave)) {
            if (!texto.isBlank() && !COLOR_HEX.matcher(texto.trim()).matches()) {
                throw new ReglaNegocioException("El color debe tener el formato #RRGGBB.");
            }
            return;
        }
        if (texto.length() > MAXIMO_TEXTO) {
            throw new ReglaNegocioException("El campo " + clave + " es demasiado largo.");
        }
    }

    private static void validarNombre(Object valor) {
        if (!(valor instanceof String nombre) || nombre.isBlank()) {
            throw new ReglaNegocioException("Escribe el nombre del gimnasio.");
        }
        if (nombre.trim().length() > MAXIMO_NOMBRE) {
            throw new ReglaNegocioException("El nombre del gimnasio admite hasta " + MAXIMO_NOMBRE + " caracteres.");
        }
    }

    static void validarImagen(String clave, String valor) {
        if (valor.isEmpty() || RUTA_API.matcher(valor).matches()) {
            return;
        }
        if (valor.startsWith("data:")) {
            FotoPerfilValidator.validar(valor, MAXIMO_IMAGEN);
            return;
        }
        if (esHttps(valor)) {
            return;
        }
        throw new ReglaNegocioException("La imagen de " + clave + " debe ser un archivo PNG, JPG, WEBP o GIF.");
    }

    private static boolean esHttps(String valor) {
        if (valor.length() > 2000) {
            return false;
        }
        try {
            URI uri = URI.create(valor);
            return "https".equals(uri.getScheme() == null ? null : uri.getScheme().toLowerCase(Locale.ROOT))
                    && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
