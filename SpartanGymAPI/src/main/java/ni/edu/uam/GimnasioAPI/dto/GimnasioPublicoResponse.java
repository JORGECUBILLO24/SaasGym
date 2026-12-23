package ni.edu.uam.GimnasioAPI.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Lo que cualquiera puede ver de un gimnasio en su página, sin iniciar sesión. Se arma campo por campo:
 * lo que no esté aquí no sale, aunque la entidad lo tenga.
 *
 * @param horario null si esta semana no tiene horario puesto
 * @param pagina  null si el gimnasio no ha editado su página
 */
public record GimnasioPublicoResponse(List<Plan> planes, Horario horario, List<Sede> sucursales, Pagina pagina) {

    /**
     * Las fotos van aparte (/api/gimnasio-publico/fotos): aquí solo se dice cuáles hay.
     *
     * @param conFoto  si tiene foto principal
     * @param contacto si se muestra el contacto; escondido, tampoco salen WhatsApp, Facebook ni Instagram
     * @param galeria  los nombres de las fotos, en orden
     */
    public record Pagina(PaginaGimnasioDto.Estilo estilo, String titulo, String descripcion, String whatsapp,
                         String facebook, String instagram, String mapa, boolean contacto, boolean conFoto,
                         List<String> galeria) {
    }

    /** @param galeria en el mismo orden que los nombres */
    public record Fotos(String principal, List<String> galeria) {
    }

    public record Plan(String nombre, BigDecimal precio, int duracionDias) {
    }

    /**
     * @param hoy     el día de hoy en la hora del gimnasio
     * @param abierto si está abierto ahora mismo, en esa misma hora
     * @param semana  de lunes a domingo, la semana de hoy
     */
    public record Horario(LocalDate hoy, boolean abierto, List<Dia> semana) {
    }

    /** @param estado ABIERTO, CERRADO o SIN_HORARIO; las horas solo van si abre, en 24 h */
    public record Dia(LocalDate fecha, String estado, String apertura, String cierre) {
    }

    public record Sede(String nombre, String direccion, String telefono) {
    }
}
