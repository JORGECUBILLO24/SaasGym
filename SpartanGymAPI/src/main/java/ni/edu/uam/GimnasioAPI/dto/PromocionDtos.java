package ni.edu.uam.GimnasioAPI.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ni.edu.uam.GimnasioAPI.util.Descuento.Tipo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Promociones y descuentos. Con ejemplos en docs/plan-suscripciones.md. */
public final class PromocionDtos {

    private static final String SIN_NULOS = "[^\\x00]*";
    private static final String CON_NULOS = "El texto tiene un carácter que no se puede guardar.";

    private PromocionDtos() {
    }

    /**
     * @param moneda    solo si descuenta un monto
     * @param meses     cuántos meses rebaja; null = mientras sea cliente
     * @param planId    null = para cualquier plan
     * @param empiezaEl primer día en que se ofrece; null = ya
     * @param terminaEl último día en que se ofrece; null = hasta que se retire
     * @param publica   sale junto al plan en la página principal
     */
    public record PromocionRequest(
            @NotBlank(message = "Escribe el nombre de la promoción.")
            @Size(max = 60, message = "El nombre admite hasta 60 caracteres.")
            @Pattern(regexp = SIN_NULOS, message = CON_NULOS)
            String nombre,
            @NotNull(message = "Indica si descuenta un porcentaje o un monto.") Tipo tipo,
            @NotNull(message = "Indica cuánto descuenta.")
            @DecimalMin(value = "0", inclusive = false, message = "El descuento debe ser mayor que cero.")
            @Digits(integer = 10, fraction = 2, message = "El descuento admite hasta 10 cifras y 2 decimales.")
            BigDecimal valor,
            @Pattern(regexp = "NIO|USD", message = "La moneda debe ser NIO o USD.")
            String moneda,
            @Min(value = 1, message = "La promoción dura al menos 1 mes.")
            @Max(value = 36, message = "La promoción dura hasta 36 meses.")
            Integer meses,
            UUID planId,
            LocalDate empiezaEl,
            LocalDate terminaEl,
            @NotNull(message = "Indica si sale en la página principal.") Boolean publica,
            @NotNull(message = "Indica si se ofrece.") Boolean activa
    ) {}

    /** @param gimnasios a cuántos se les está aplicando hoy */
    public record PromocionResponse(
            UUID id,
            String nombre,
            Tipo tipo,
            BigDecimal valor,
            String moneda,
            Integer meses,
            UUID planId,
            String plan,
            LocalDate empiezaEl,
            LocalDate terminaEl,
            boolean publica,
            boolean activa,
            long gimnasios
    ) {
        public boolean seOfrece(LocalDate hoy) {
            return activa && (empiezaEl == null || !empiezaEl.isAfter(hoy)) && (terminaEl == null || !terminaEl.isBefore(hoy));
        }
    }

    /**
     * El descuento de un cliente. Con {@code promocionId} sale de la promoción; sin él, es uno especial.
     *
     * @param meses null = mientras sea cliente
     */
    public record DescuentoRequest(
            UUID promocionId,
            @Size(max = 60, message = "El nombre admite hasta 60 caracteres.")
            @Pattern(regexp = SIN_NULOS, message = CON_NULOS)
            String nombre,
            Tipo tipo,
            @DecimalMin(value = "0", inclusive = false, message = "El descuento debe ser mayor que cero.")
            @Digits(integer = 10, fraction = 2, message = "El descuento admite hasta 10 cifras y 2 decimales.")
            BigDecimal valor,
            @Min(value = 1, message = "El descuento dura al menos 1 mes.")
            @Max(value = 36, message = "El descuento dura hasta 36 meses.")
            Integer meses
    ) {}
}
