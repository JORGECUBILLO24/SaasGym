package ni.edu.uam.GimnasioAPI.util;

import java.util.EnumSet;
import java.util.List;

/**
 * Las partes de la aplicación que un plan incluye o no. Las demás (socios, membresías, entrada, personal,
 * sucursales y configuración) van siempre: sin ellas no hay gimnasio que administrar.
 *
 * <p>Apagar una no borra ni esconde lo guardado: la web quita sus pantallas y la API no acepta cambios.
 */
public enum ModuloPlan {
    TIENDA("La tienda"),
    FINANZAS("Finanzas"),
    REPORTES("Descargar reportes"),
    RUTINAS("Crear y cambiar rutinas"),
    PAGINA("Personalizar la página pública"),
    COMIDAS_IA("El análisis de comidas con IA");

    private final String nombre;

    ModuloPlan(String nombre) {
        this.nombre = nombre;
    }

    public String nombre() {
        return nombre;
    }

    public static List<ModuloPlan> todos() {
        return List.copyOf(EnumSet.allOf(ModuloPlan.class));
    }

    /** El módulo del que depende un cambio, o null si va siempre. Consultar no depende de ninguno. */
    public static ModuloPlan delCambio(String metodo, String ruta) {
        if ("GET".equalsIgnoreCase(metodo) || "HEAD".equalsIgnoreCase(metodo) || "OPTIONS".equalsIgnoreCase(metodo)) {
            return null;
        }
        if (bajo(ruta, "/api/inventario") || bajo(ruta, "/api/ventas/productos")) {
            // Cancelar un pedido o anular una venta se puede siempre: devuelve productos.
            return ruta.endsWith("/cancelar") || ruta.endsWith("/anular") ? null : TIENDA;
        }
        if (bajo(ruta, "/api/finanzas")) {
            return FINANZAS;
        }
        if (bajo(ruta, "/api/reportes")) {
            return REPORTES;
        }
        if (bajo(ruta, "/api/rutinas")) {
            // Marcar un ejercicio como hecho es del socio que entrena, no de quien arma la rutina.
            return ruta.endsWith("/completar") ? null : RUTINAS;
        }
        if (bajo(ruta, "/api/pagina-gimnasio")) {
            return PAGINA;
        }
        return bajo(ruta, "/api/comidas/analizar") ? COMIDAS_IA : null;
    }

    private static boolean bajo(String ruta, String base) {
        return ruta.equals(base) || ruta.startsWith(base + "/");
    }
}
