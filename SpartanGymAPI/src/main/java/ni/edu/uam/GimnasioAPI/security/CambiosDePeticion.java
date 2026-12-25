package ni.edu.uam.GimnasioAPI.security;

import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Lo que va cambiando durante una petición, para anotarlo en el historial si termina bien. */
public final class CambiosDePeticion {

    private static final String ATRIBUTO = CambiosDePeticion.class.getName();
    private static final int MAXIMO = 40;
    private static final int LARGO = 120;

    /** Un campo con lo que decía y lo que dice. */
    public record Cambio(String campo, String antes, String despues) {
    }

    private String sobre;
    private final List<Cambio> cambios = new ArrayList<>();

    /** null fuera de una petición: lo que hace el sistema solo no lo hizo nadie del personal. */
    public static CambiosDePeticion actual() {
        RequestAttributes peticion = RequestContextHolder.getRequestAttributes();
        if (peticion == null) {
            return null;
        }
        CambiosDePeticion actual = (CambiosDePeticion) peticion.getAttribute(ATRIBUTO, RequestAttributes.SCOPE_REQUEST);
        if (actual == null) {
            actual = new CambiosDePeticion();
            peticion.setAttribute(ATRIBUTO, actual, RequestAttributes.SCOPE_REQUEST);
        }
        return actual;
    }

    /** Para lo que se guarda con SQL directo, que no pasa por Hibernate. */
    public static void anotarSobre(String que) {
        CambiosDePeticion actual = actual();
        if (actual != null) {
            actual.sobre = que;
        }
    }

    public static void anotar(String campo, String antes, String despues) {
        CambiosDePeticion actual = actual();
        if (actual != null && !Objects.equals(antes, despues)) {
            actual.agregar(campo, antes, despues);
        }
    }

    /** El primero que se nombra es del que trata la petición; los demás cambian por él. */
    public void sobreSiFalta(String que) {
        if (sobre == null) {
            sobre = que;
        }
    }

    public void agregar(String campo, String antes, String despues) {
        if (cambios.size() < MAXIMO) {
            cambios.add(new Cambio(campo, corto(antes), corto(despues)));
        }
    }

    private static String corto(String texto) {
        return texto == null || texto.length() <= LARGO ? texto : texto.substring(0, LARGO) + "…";
    }

    public String sobre() {
        return sobre;
    }

    public List<Cambio> cambios() {
        return cambios;
    }
}
