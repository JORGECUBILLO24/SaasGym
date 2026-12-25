package ni.edu.uam.GimnasioAPI.util;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Lo que un puesto deja hacer. Un permiso solo quita: nadie llega más lejos que su rol. Quien no tiene
 * puesto puede todo lo de su rol.
 */
public enum Permiso {
    COBRAR("Cobrar membresías y confirmar transferencias", "ROLE_RECEPCIONISTA"),
    ANULAR("Anular cobros, ventas y movimientos"),
    FACTURAS("Emitir facturas fiscales", "ROLE_RECEPCIONISTA"),
    CAJA("Ver y cerrar la caja", "ROLE_RECEPCIONISTA"),
    FINANZAS("Ver y anotar en Finanzas"),
    REPORTES("Ver las cifras del inicio y los reportes"),
    SOCIOS("Editar, congelar e importar socios", "ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR"),
    ENTRADAS("Registrar entradas", "ROLE_RECEPCIONISTA"),
    TIENDA("Vender y atender pedidos", "ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR"),
    INVENTARIO("Cambiar productos y existencias"),
    PLANES("Cambiar planes, precios y premios por racha"),
    CLASES("Cambiar clases y apuntar socios", "ROLE_RECEPCIONISTA"),
    RUTINAS("Crear y cambiar rutinas", "ROLE_ENTRENADOR"),
    MENSAJES("Enviar avisos a todos los socios"),
    CONFIGURACION("Cambiar configuración, sucursales, horario y cuentas de banco"),
    HISTORIAL("Ver el historial de cambios");

    /** Lo que se necesita para una petición. */
    public enum Exigencia { NADA, UN_PERMISO, SIN_PUESTO }

    /** @param permiso solo con {@link Exigencia#UN_PERMISO} */
    public record Regla(Exigencia exige, Permiso permiso) {
        static final Regla NADA = new Regla(Exigencia.NADA, null);
        static final Regla SIN_PUESTO = new Regla(Exigencia.SIN_PUESTO, null);
    }

    private final String nombre;
    private final Set<String> roles;

    /** Administración los tiene todos; aquí van los demás roles que también. */
    Permiso(String nombre, String... otrosRoles) {
        this.nombre = nombre;
        this.roles = Set.of(otrosRoles);
    }

    public String nombre() {
        return nombre;
    }

    public boolean aplicaA(String rol) {
        return "ROLE_ADMIN".equals(rol) || roles.contains(rol);
    }

    public static List<Permiso> de(String rol) {
        return Arrays.stream(values()).filter(p -> p.aplicaA(rol)).toList();
    }

    public static Set<Permiso> leer(String guardados) {
        return guardados == null || guardados.isBlank() ? EnumSet.noneOf(Permiso.class)
                : Arrays.stream(guardados.split(",")).map(Permiso::valueOf)
                .collect(Collectors.toCollection(() -> EnumSet.noneOf(Permiso.class)));
    }

    /**
     * @param ruta el patrón del endpoint, no lo que escribió el cliente: «/api/%66inanzas» es la misma ruta
     */
    public static Regla para(String metodo, String ruta) {
        boolean lee = "GET".equalsIgnoreCase(metodo) || "HEAD".equalsIgnoreCase(metodo) || "OPTIONS".equalsIgnoreCase(metodo);
        if (ruta.equals("/api/puestos/mio")) {
            return Regla.NADA;
        }
        if (bajo(ruta, "/api/puestos", "/api/claves")) {
            return Regla.SIN_PUESTO;
        }
        if (bajo(ruta, "/api/historial")) {
            return con(HISTORIAL);
        }
        if (!lee && ruta.endsWith("/anular")) {
            return con(ANULAR);
        }
        if (bajo(ruta, "/api/finanzas")) {
            return con(FINANZAS);
        }
        if (bajo(ruta, "/api/reportes")) {
            return con(REPORTES);
        }
        if (bajo(ruta, "/api/caja")) {
            return con(CAJA);
        }
        if (lee) {
            return Regla.NADA;
        }
        if (bajo(ruta, "/api/fiscal/facturas")) {
            return con(FACTURAS);
        }
        // Lo propio de cada quien, y lo que hace el socio.
        if (bajo(ruta, "/api/auth", "/api/operacion", "/api/conversaciones", "/api/personal/me", "/api/socios/me",
                "/api/comidas", "/api/entrenamientos", "/api/objetivo-fisico", "/api/pagos/mi-membresia",
                "/api/ventas/productos/mi-compra")) {
            return Regla.NADA;
        }
        if (bajo(ruta, "/api/pagos", "/api/membresias/comprar")) {
            return con(COBRAR);
        }
        if (bajo(ruta, "/api/ventas/productos")) {
            return con(TIENDA);
        }
        if (bajo(ruta, "/api/inventario")) {
            return con(INVENTARIO);
        }
        if (bajo(ruta, "/api/membresias", "/api/rachas")) {
            return con(PLANES);
        }
        if (bajo(ruta, "/api/clases")) {
            return con(CLASES);
        }
        if (bajo(ruta, "/api/rutinas", "/api/catalogo")) {
            return con(RUTINAS);
        }
        if (bajo(ruta, "/api/notificaciones/globales")) {
            return con(MENSAJES);
        }
        if (bajo(ruta, "/api/socios", "/api/usuarios", "/api/progreso")) {
            return con(SOCIOS);
        }
        if (bajo(ruta, "/api/asistencias", "/api/asistencia")) {
            return con(ENTRADAS);
        }
        if (bajo(ruta, "/api/configuracion", "/api/sucursales", "/api/horario", "/api/pagina-gimnasio", "/api/cuentas-bancarias")) {
            return con(CONFIGURACION);
        }
        // Personal, datos fiscales y cualquier cosa nueva que nadie haya clasificado: solo sin puesto.
        return Regla.SIN_PUESTO;
    }

    private static Regla con(Permiso permiso) {
        return new Regla(Exigencia.UN_PERMISO, permiso);
    }

    private static boolean bajo(String ruta, String... bases) {
        for (String base : bases) {
            if (ruta.equals(base) || ruta.startsWith(base + "/")) {
                return true;
            }
        }
        return false;
    }
}
