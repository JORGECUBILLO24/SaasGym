package ni.edu.uam.GimnasioAPI.ia;

import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lectura defensiva de lo que responde la IA: textos recortados, números dentro de rangos
 * creíbles y opciones de una lista cerrada. Una alucinación nunca guarda 90 000 kcal.
 */
public final class LecturaIa {

    private LecturaIa() {
    }

    /** Texto recortado; si la IA no lo mandó, el valor por defecto. */
    public static String texto(JsonNode nodo, String campo, int maximo, String porDefecto) {
        JsonNode valor = nodo.path(campo);
        String limpio = valor.isString() ? valor.asString().strip() : "";
        if (limpio.isEmpty()) return porDefecto;
        return limpio.length() > maximo ? limpio.substring(0, maximo).strip() + "…" : limpio;
    }

    public static List<String> lista(JsonNode nodo, String campo, int maximo, int largoMaximo) {
        List<String> salida = new ArrayList<>();
        JsonNode valor = nodo.path(campo);
        if (valor.isArray()) {
            for (JsonNode item : valor) {
                if (item.isString() && !item.asString().isBlank() && salida.size() < maximo) {
                    String limpio = item.asString().strip();
                    salida.add(limpio.length() > largoMaximo ? limpio.substring(0, largoMaximo).strip() + "…" : limpio);
                }
            }
        }
        return List.copyOf(salida);
    }

    /** Número acotado a [min, max]; 0 o min si no es número. */
    public static double numero(JsonNode nodo, String campo, double min, double max) {
        Double valor = numeroOpcional(nodo, campo);
        if (valor == null) return min;
        return Math.min(max, Math.max(min, valor));
    }

    /** null si la IA no mandó un número válido. */
    public static Double numeroOpcional(JsonNode nodo, String campo) {
        JsonNode valor = nodo.path(campo);
        double numero;
        if (valor.isNumber()) {
            numero = valor.asDouble();
        } else if (valor.isString()) {
            try {
                numero = Double.parseDouble(valor.asString().replace(',', '.').replaceAll("[^0-9.]", ""));
            } catch (NumberFormatException e) {
                return null;
            }
        } else {
            return null;
        }
        return Double.isNaN(numero) || Double.isInfinite(numero) ? null : numero;
    }

    public static String opcion(JsonNode nodo, String campo, Set<String> validas, String porDefecto) {
        String valor = nodo.path(campo).asString("").strip().toUpperCase(Locale.ROOT);
        return validas.contains(valor) ? valor : porDefecto;
    }
}
