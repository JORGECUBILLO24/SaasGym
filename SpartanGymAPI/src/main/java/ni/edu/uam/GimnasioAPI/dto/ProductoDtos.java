package ni.edu.uam.GimnasioAPI.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ni.edu.uam.GimnasioAPI.util.Descuento.Tipo;
import ni.edu.uam.GimnasioAPI.util.ModuloPlan;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Lo que enseña la página principal y lo que la plataforma escribe para ella. */
public final class ProductoDtos {

    private ProductoDtos() {
    }

    /**
     * @param whatsapp          con código de país, solo dígitos
     * @param politicaReembolso texto: una línea en blanco separa párrafos, «# » abre un subtítulo y «- » un punto
     */
    public record AjustesRequest(
            @Email(message = "Revisa el correo.")
            @Size(max = 100, message = "El correo admite hasta 100 caracteres.")
            String correo,
            @Pattern(regexp = "(\\d{8,15})?", message = "El WhatsApp va con código de país, solo números: de 8 a 15.")
            String whatsapp,
            @Size(max = 10_000, message = "La política admite hasta 10,000 caracteres.")
            @Pattern(regexp = "[^\\x00]*", message = "El texto tiene un carácter que no se puede guardar.")
            String politicaReembolso,
            @NotNull(message = "Indica si la política se publica.") Boolean politicaPublicada
    ) {}

    public record AjustesResponse(
            String correo,
            String whatsapp,
            String politicaReembolso,
            boolean politicaPublicada,
            LocalDate politicaCambiadaEl,
            String actualizadoPor,
            Instant actualizadoEn
    ) {}

    // --- Público: sin sesión ---

    /** Con ningún dato de los gimnasios: ni cuántos tienen cada plan. {@code politicaReembolso} es null si no está publicada. */
    public record ProductoResponse(ContactoProducto contacto, List<PlanPublico> planes, PoliticaPublica politicaReembolso) {}

    public record ContactoProducto(String correo, String whatsapp) {}

    public record PoliticaPublica(String texto, LocalDate cambiadaEl) {}

    /** @param promocion la que más rebaja de las que hoy se ofrecen para este plan; null si no hay */
    public record PlanPublico(
            UUID id,
            String nombre,
            String descripcion,
            BigDecimal precio,
            String moneda,
            Integer maxSucursales,
            Integer maxPersonal,
            Integer maxSocios,
            List<ModuloPlan> modulos,
            PromocionPublica promocion
    ) {}

    /** @param precio lo que queda pagando al mes con ella */
    public record PromocionPublica(String nombre, Tipo tipo, BigDecimal valor, Integer meses, LocalDate terminaEl, BigDecimal precio) {}
}
