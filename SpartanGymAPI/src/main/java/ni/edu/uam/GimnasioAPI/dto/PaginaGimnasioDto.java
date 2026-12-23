package ni.edu.uam.GimnasioAPI.dto;

import java.math.BigDecimal;
import java.util.List;

/** La página pública de un gimnasio, vista por el administrador que la edita. */
public final class PaginaGimnasioDto {

    private PaginaGimnasioDto() {
    }

    public enum Estilo { DISCO, FOTO, RECEPCION }

    /** Lo que se guarda y lo que se edita. Un texto vacío deja el de siempre. */
    public record Pagina(Estilo estilo, String titulo, String descripcion, String whatsapp, String facebook,
                         String instagram, String mapa, Mostrar mostrar, List<Integer> planesOcultos,
                         String fotoPrincipal, List<Foto> galeria) {
    }

    /** Sin valor es que sí: solo se guarda lo que el gimnasio escondió a propósito. */
    public record Mostrar(Boolean planes, Boolean horario, Boolean sucursales, Boolean galeria, Boolean contacto) {
    }

    public record Foto(String nombre, String imagen) {
    }

    /**
     * Todo lo que hace falta para editar y ver la vista previa, también lo que hoy está escondido.
     *
     * @param pagina null si nunca la editó
     */
    public record Editable(String slug, Pagina pagina, List<Plan> planes, GimnasioPublicoResponse.Horario horario,
                           List<GimnasioPublicoResponse.Sede> sucursales) {
    }

    public record Plan(Integer id, String nombre, BigDecimal precio, int duracionDias) {
    }
}
