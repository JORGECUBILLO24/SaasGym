package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;

import java.util.Locale;
import java.util.regex.Pattern;

public final class ValidacionCuenta {

    private static final Pattern EMAIL = Pattern.compile(
            "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$"
    );

    private ValidacionCuenta() {
    }

    public static String email(String valor) {
        String normalizado = valor == null ? "" : valor.trim().toLowerCase(Locale.ROOT);
        if (normalizado.isBlank() || !EMAIL.matcher(normalizado).matches() || normalizado.length() > 100) {
            throw new ReglaNegocioException("Ingresa un correo electrónico válido.");
        }
        return normalizado;
    }

    public static String password(String valor) {
        if (valor == null || valor.length() < 8) {
            throw new ReglaNegocioException("La contraseña debe tener al menos 8 caracteres.");
        }
        return valor;
    }

    public static String requerido(String valor, String campo) {
        String normalizado = valor == null ? "" : valor.trim();
        if (normalizado.isBlank()) {
            throw new ReglaNegocioException("El campo " + campo + " es obligatorio.");
        }
        return normalizado;
    }

    /** Teléfono opcional: dígitos, espacios, +, guiones y paréntesis. null si viene vacío. */
    public static String telefono(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String normalizado = valor.trim().replaceAll("\\s+", " ");
        if (!normalizado.matches("[0-9+()\\- ]{7,20}") || normalizado.replaceAll("\\D", "").length() < 7) {
            throw new ReglaNegocioException("Ingresa un teléfono válido (mínimo 7 dígitos).");
        }
        return normalizado;
    }

    /** Texto libre opcional con largo máximo. null si viene vacío. */
    public static String opcional(String valor, String campo, int maximo) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String normalizado = valor.trim();
        if (normalizado.length() > maximo) {
            throw new ReglaNegocioException("El campo " + campo + " admite hasta " + maximo + " caracteres.");
        }
        return normalizado;
    }

    /**
     * Cédula opcional: se guarda sin espacios ni guiones y en mayúsculas, para que
     * "001-010190-0001a" y "0010101900001A" cuenten como la misma. null si viene vacía.
     */
    public static String cedula(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String normalizada = valor.replaceAll("[\\s-]", "").toUpperCase(java.util.Locale.ROOT);
        if (!normalizada.matches("[0-9A-Z]{5,20}")) {
            throw new ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException(
                    "La cédula solo puede tener números, letras y guiones.");
        }
        return normalizada;
    }
}
