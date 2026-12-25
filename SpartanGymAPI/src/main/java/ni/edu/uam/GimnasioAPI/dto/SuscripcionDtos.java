package ni.edu.uam.GimnasioAPI.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ni.edu.uam.GimnasioAPI.util.Descuento.Tipo;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Estado;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Modalidad;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Contrato de las suscripciones. Con ejemplos en docs/plan-suscripciones.md. */
public final class SuscripcionDtos {

    /** PostgreSQL no guarda el carácter nulo en un texto. */
    private static final String SIN_NULOS = "[^\\x00]*";
    private static final String CON_NULOS = "El texto tiene un carácter que no se puede guardar.";

    private SuscripcionDtos() {
    }

    // --- Lo que pide la plataforma ---

    /** Reemplaza el precio completo: los extras que no vengan se quitan. */
    public record PrecioRequest(
            @NotNull(message = "Indica el precio base mensual.")
            @DecimalMin(value = "0", message = "El precio base no puede ser negativo.")
            @Digits(integer = 10, fraction = 2, message = "El precio base admite hasta 10 cifras y 2 decimales.")
            BigDecimal precioBase,
            @NotBlank(message = "Indica la moneda de cobro.")
            @Pattern(regexp = "NIO|USD", message = "La moneda de cobro debe ser NIO o USD.")
            String monedaCobro,
            @NotNull(message = "Indica los extras; si no hay, una lista vacía.")
            @Size(max = 20, message = "Se admiten hasta 20 extras.")
            List<@NotNull(message = "Hay un extra vacío.") @Valid Extra> extras
    ) {}

    public record Extra(
            @NotBlank(message = "Cada extra necesita un nombre.")
            @Size(max = 80, message = "El nombre del extra admite hasta 80 caracteres.")
            @Pattern(regexp = SIN_NULOS, message = CON_NULOS)
            String nombre,
            @NotNull(message = "Cada extra necesita un monto.")
            @DecimalMin(value = "0", message = "El monto del extra no puede ser negativo.")
            @Digits(integer = 10, fraction = 2, message = "El monto del extra admite hasta 10 cifras y 2 decimales.")
            BigDecimal monto
    ) {}

    /**
     * @param venceEl             último día pagado o de prueba; no va si es SIN_COBRO
     * @param confirmarSuspension hace falta si con esa fecha el gimnasio queda suspendido ya mismo
     */
    public record VigenciaRequest(
            @NotNull(message = "Indica si el gimnasio queda sin cobro, en prueba o con cobro.") Modalidad modalidad,
            LocalDate venceEl,
            Boolean confirmarSuspension
    ) {}

    /** @param clave la genera la web al abrir el formulario; un doble clic trae la misma */
    public record DiasRequest(
            @NotNull(message = "Falta la clave de la operación.") UUID clave,
            @NotNull(message = "Indica cuántos días.")
            @Min(value = 1, message = "Indica al menos 1 día.")
            @Max(value = 365, message = "Se pueden dar hasta 365 días.")
            Integer dias,
            @Size(max = 300, message = "La nota admite hasta 300 caracteres.")
            @Pattern(regexp = SIN_NULOS, message = CON_NULOS)
            String nota
    ) {}

    /** @param clave la genera la web al abrir el formulario; un doble clic trae la misma */
    public record PagoSuscripcionRequest(
            @NotNull(message = "Falta la clave de la operación.") UUID clave,
            @NotNull(message = "Indica la fecha del pago.") LocalDate fecha,
            @NotNull(message = "Indica el monto del pago.")
            @DecimalMin(value = "0", inclusive = false, message = "El monto del pago debe ser mayor que cero.")
            @Digits(integer = 10, fraction = 2, message = "El monto del pago admite hasta 10 cifras y 2 decimales.")
            BigDecimal monto,
            @NotBlank(message = "Indica el método de pago.")
            @Pattern(regexp = "Efectivo|Transferencia|Tarjeta|Otro",
                    message = "El método debe ser Efectivo, Transferencia, Tarjeta u Otro.")
            String metodo,
            @NotNull(message = "Indica cuántos meses cubre.")
            @Min(value = 1, message = "El pago cubre al menos 1 mes.")
            @Max(value = 24, message = "El pago cubre hasta 24 meses.")
            Integer meses,
            @Size(max = 300, message = "La nota admite hasta 300 caracteres.")
            @Pattern(regexp = SIN_NULOS, message = CON_NULOS)
            String nota
    ) {}

    public record AnularPagoRequest(
            @NotBlank(message = "Escribe por qué se anula el pago.")
            @Size(max = 300, message = "El motivo admite hasta 300 caracteres.")
            @Pattern(regexp = SIN_NULOS, message = CON_NULOS)
            String motivo,
            Boolean confirmarSuspension
    ) {}

    /**
     * Dinero devuelto de un pago que sí se hizo.
     *
     * @param clave la genera la web al abrir el formulario; un doble clic trae la misma
     * @param meses de servicio que se le quitan con la devolución; 0 si conserva todo
     */
    public record ReembolsoRequest(
            @NotNull(message = "Falta la clave de la operación.") UUID clave,
            @NotNull(message = "Indica la fecha del reembolso.") LocalDate fecha,
            @NotNull(message = "Indica cuánto se devolvió.")
            @DecimalMin(value = "0", inclusive = false, message = "El reembolso debe ser mayor que cero.")
            @Digits(integer = 10, fraction = 2, message = "El reembolso admite hasta 10 cifras y 2 decimales.")
            BigDecimal monto,
            @NotBlank(message = "Indica cómo se devolvió.")
            @Pattern(regexp = "Efectivo|Transferencia|Tarjeta|Otro",
                    message = "El método debe ser Efectivo, Transferencia, Tarjeta u Otro.")
            String metodo,
            @NotBlank(message = "Escribe por qué se reembolsa.")
            @Size(max = 300, message = "El motivo admite hasta 300 caracteres.")
            @Pattern(regexp = SIN_NULOS, message = CON_NULOS)
            String motivo,
            @NotNull(message = "Indica cuántos meses se le quitan; si ninguno, 0.")
            @Min(value = 0, message = "Los meses no pueden ser negativos.")
            @Max(value = 24, message = "Se pueden quitar hasta 24 meses.")
            Integer meses,
            Boolean confirmarSuspension
    ) {}

    // --- Lo que ve la plataforma ---

    /**
     * Lo de la lista de gimnasios.
     *
     * @param enPrueba      no cambia de estado al faltar 7 días: sigue siendo una prueba que termina
     * @param proximoCobro  último día pagado o de prueba; null si no se cobra
     * @param diasRestantes negativo si ya venció; null si no se cobra
     */
    public record SuscripcionResumen(
            Estado estado,
            boolean enPrueba,
            LocalDate proximoCobro,
            Long diasRestantes,
            BigDecimal total,
            String monedaCobro,
            boolean porDarDeBaja
    ) {}

    /**
     * @param promocionId null si es especial, o si la promoción ya se eliminó
     * @param monto       lo que rebaja hoy al mes
     * @param hasta       último día con descuento; null = mientras sea cliente
     */
    public record DescuentoAplicado(UUID promocionId, String nombre, Tipo tipo, BigDecimal valor, BigDecimal monto, LocalDate hasta) {}

    /**
     * @param subtotal        precio base más extras; {@code total} es eso menos el descuento
     * @param descuento       null si no tiene, o si ya se le terminó
     * @param seSuspendeEl    primer día sin servicio si no paga; null si no se cobra
     * @param suspendidoDesde null si no está suspendido por pago
     */
    public record SuscripcionDetalle(
            Estado estado,
            boolean enPrueba,
            LocalDate proximoCobro,
            Long diasRestantes,
            BigDecimal total,
            String monedaCobro,
            boolean porDarDeBaja,
            Modalidad modalidad,
            BigDecimal precioBase,
            List<Extra> extras,
            LocalDate seSuspendeEl,
            LocalDate suspendidoDesde,
            BigDecimal subtotal,
            DescuentoAplicado descuento
    ) {}

    public record PagoSuscripcion(
            UUID id,
            LocalDate fecha,
            BigDecimal monto,
            String moneda,
            String metodo,
            int meses,
            String nota,
            String registradoPor,
            Instant registradoEn,
            boolean anulado,
            String anuladoPor,
            Instant anuladoEn,
            String anuladoMotivo,
            List<Reembolso> reembolsos
    ) {
        /** Lo devuelto, sin los reembolsos anulados. */
        public BigDecimal reembolsado() {
            return reembolsos.stream().filter(reembolso -> !reembolso.anulado()).map(Reembolso::monto)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
        }

        public int mesesQuitados() {
            return reembolsos.stream().filter(reembolso -> !reembolso.anulado()).mapToInt(Reembolso::meses).sum();
        }
    }

    /** En la moneda del pago. */
    public record Reembolso(
            UUID id,
            LocalDate fecha,
            BigDecimal monto,
            String metodo,
            String motivo,
            int meses,
            String registradoPor,
            Instant registradoEn,
            boolean anulado,
            String anuladoPor,
            Instant anuladoEn,
            String anuladoMotivo
    ) {}

    public record PagoRegistradoResponse(PagoSuscripcion pago, SuscripcionDetalle suscripcion) {}

    /** @param autor correo de la cuenta de plataforma; null si pasó solo, al cumplirse la fecha */
    public record EventoGimnasio(String tipo, String autor, Instant fecha, String detalle) {}

    public record SociosNuevosMes(String mes, long cantidad) {}

    public record DetalleGimnasioResponse(
            UUID id,
            String nombre,
            String slug,
            String moneda,
            boolean activo,
            boolean suspendidoManual,
            Instant fechaAlta,
            long sucursales,
            long sociosRegistrados,
            long sociosConAccesoHoy,
            Instant ultimaActividad,
            String correo,
            String telefono,
            List<SociosNuevosMes> sociosNuevosPorMes,
            SuscripcionDetalle suscripcion,
            List<PagoSuscripcion> pagos,
            List<EventoGimnasio> historial,
            PlanDtos.PlanDelGimnasio plan,
            int numero
    ) {}

    public record MontoPorMoneda(String moneda, BigDecimal total) {}

    /**
     * @param gimnasiosActivos       ni suspendidos a mano ni por pago
     * @param sociosConAcceso        solo de los gimnasios activos: en uno suspendido no entra nadie
     * @param ingresoMensualEsperado gimnasios activos con cobro, sin contar los que están en prueba
     * @param cobrosPorVencer        vencen de hoy a 7 días, incluidas las pruebas que terminan
     * @param cobrosVencidos         vencidos que siguen en los días de margen
     */
    public record ResumenPlataformaResponse(
            long gimnasiosActivos,
            long sociosConAcceso,
            List<MontoPorMoneda> ingresoMensualEsperado,
            long cobrosPorVencer,
            long cobrosVencidos,
            long suspendidosPorPago,
            long porDarDeBaja
    ) {}

    // --- Lo que ve el dueño ---

    /**
     * El aviso de /admin. Sin montos ni historial. Con {@code avisar} en false lo demás va en null.
     *
     * @param diasRestantes negativo si ya venció y está en los días de margen
     */
    public record AvisoSuscripcionResponse(
            boolean avisar,
            Estado estado,
            Boolean enPrueba,
            LocalDate venceEl,
            Long diasRestantes,
            LocalDate seSuspendeEl
    ) {}
}
