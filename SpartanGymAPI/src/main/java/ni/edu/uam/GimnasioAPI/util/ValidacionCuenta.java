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

    /** BCrypt no admite más de 72 bytes: con más, Spring lanza una excepción y la API daba 500. */
    public static final int MAXIMO_BYTES_PASSWORD = 72;

    /**
     * Las más usadas en filtraciones: son lo primero que prueba cualquier ataque de diccionario,
     * así que no se aceptan aunque cumplan el largo mínimo.
     */
    private static final java.util.Set<String> PASSWORDS_COMUNES = java.util.Set.of(
            "12345678", "123456789", "1234567890", "87654321", "11111111", "00000000",
            "password", "password1", "password123", "contraseña", "contrasena", "qwerty123",
            "qwertyuiop", "asdfghjkl", "abc12345", "abcd1234", "iloveyou", "teamo123",
            "admin123", "administrador", "gimnasio", "gimnasio123", "spartan123", "saasgym123"
    );

    public static String password(String valor) {
        if (valor == null || valor.length() < 8) {
            throw new ReglaNegocioException("La contraseña debe tener al menos 8 caracteres.");
        }
        if (valor.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAXIMO_BYTES_PASSWORD) {
            throw new ReglaNegocioException("La contraseña es demasiado larga: usa hasta 72 caracteres (menos si lleva tildes o símbolos).");
        }
        if (valor.isBlank() || valor.chars().distinct().count() == 1) {
            throw new ReglaNegocioException("La contraseña no puede ser un mismo carácter repetido.");
        }
        if (PASSWORDS_COMUNES.contains(valor.toLowerCase(Locale.ROOT))) {
            throw new ReglaNegocioException("Esa contraseña es de las más usadas y fácil de adivinar. Elige otra.");
        }
        return valor;
    }

    /** Una contraseña que BCrypt no puede procesar nunca coincide: se trata como credencial inválida. */
    public static boolean passwordProcesable(String valor) {
        return valor != null && valor.getBytes(java.nio.charset.StandardCharsets.UTF_8).length <= MAXIMO_BYTES_PASSWORD;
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
