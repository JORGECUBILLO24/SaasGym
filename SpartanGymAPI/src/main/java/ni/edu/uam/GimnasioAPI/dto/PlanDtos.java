package ni.edu.uam.GimnasioAPI.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ni.edu.uam.GimnasioAPI.util.ModuloPlan;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Estado;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Contrato de los planes que vende la plataforma. Con ejemplos en docs/plan-suscripciones.md. */
public final class PlanDtos {

    private static final String SIN_NULOS = "[^\\x00]*";
    private static final String CON_NULOS = "El texto tiene un carácter que no se puede guardar.";

    private PlanDtos() {
    }

    /**
     * Los máximos en null son «sin límite».
     *
     * @param aplicarPrecio al editar: cambia también el precio de los gimnasios que pagan el del plan. Los
     *                      que tienen un precio especial lo conservan
     * @param publico       sale en la página principal; si no, es un plan especial que se asigna a mano
     */
    public record PlanRequest(
            @NotBlank(message = "Escribe el nombre del plan.")
            @Size(max = 60, message = "El nombre admite hasta 60 caracteres.")
            @Pattern(regexp = SIN_NULOS, message = CON_NULOS)
            String nombre,
            @Size(max = 300, message = "La descripción admite hasta 300 caracteres.")
            @Pattern(regexp = SIN_NULOS, message = CON_NULOS)
            String descripcion,
            @NotNull(message = "Indica el precio al mes.")
            @DecimalMin(value = "0", message = "El precio no puede ser negativo.")
            @Digits(integer = 10, fraction = 2, message = "El precio admite hasta 10 cifras y 2 decimales.")
            BigDecimal precio,
            @NotBlank(message = "Indica la moneda.")
            @Pattern(regexp = "NIO|USD", message = "La moneda debe ser NIO o USD.")
            String moneda,
            @Min(value = 1, message = "El plan debe permitir al menos 1 sucursal.")
            @Max(value = 1_000_000, message = "Para tantas sucursales, deja el plan sin límite.")
            Integer maxSucursales,
            @Min(value = 1, message = "El plan debe permitir al menos 1 persona de personal: el administrador.")
            @Max(value = 1_000_000, message = "Para tanto personal, deja el plan sin límite.")
            Integer maxPersonal,
            @Min(value = 1, message = "El plan debe permitir al menos 1 socio.")
            @Max(value = 1_000_000, message = "Para tantos socios, deja el plan sin límite.")
            Integer maxSocios,
            @NotNull(message = "Indica qué partes incluye; si ninguna, una lista vacía.")
            Set<@NotNull(message = "Hay una parte vacía.") ModuloPlan> modulos,
            @NotNull(message = "Indica si el plan se ofrece.") Boolean activo,
            Boolean aplicarPrecio,
            Boolean publico
    ) {}

    /** @param gimnasios cuántos lo tienen */
    public record PlanResponse(
            UUID id,
            String nombre,
            String descripcion,
            BigDecimal precio,
            String moneda,
            Integer maxSucursales,
            Integer maxPersonal,
            Integer maxSocios,
            List<ModuloPlan> modulos,
            boolean activo,
            long gimnasios,
            boolean publico
    ) {}

    /** @param planId null deja al gimnasio sin plan: sin límites y con todo */
    public record AsignarPlanRequest(
            UUID planId,
            @Min(value = 0, message = "Las sucursales de más no pueden ser negativas.")
            @Max(value = 100_000, message = "Son demasiadas sucursales de más.")
            Integer sucursalesAdicionales,
            @Min(value = 0, message = "El personal de más no puede ser negativo.")
            @Max(value = 100_000, message = "Es demasiado personal de más.")
            Integer personalAdicional,
            @Min(value = 0, message = "Los socios de más no pueden ser negativos.")
            @Max(value = 100_000, message = "Son demasiados socios de más.")
            Integer sociosAdicionales,
            Set<@NotNull(message = "Hay una parte vacía.") ModuloPlan> modulosAdicionales,
            Boolean usarPrecioDelPlan
    ) {
        /** Lo que no se manda es cero, nada o no. */
        public AsignarPlanRequest {
            sucursalesAdicionales = sucursalesAdicionales == null ? Integer.valueOf(0) : sucursalesAdicionales;
            personalAdicional = personalAdicional == null ? Integer.valueOf(0) : personalAdicional;
            sociosAdicionales = sociosAdicionales == null ? Integer.valueOf(0) : sociosAdicionales;
            modulosAdicionales = modulosAdicionales == null ? Set.of() : modulosAdicionales;
            usarPrecioDelPlan = Boolean.TRUE.equals(usarPrecioDelPlan);
        }

        public static AsignarPlanRequest sinAdicionales(UUID planId, boolean usarPrecio) {
            return new AsignarPlanRequest(planId, 0, 0, 0, null, usarPrecio);
        }
    }

    /**
     * @param maximo      lo del plan más lo adicional; null = sin límite
     * @param adicionales lo que se le dio de más, ya sumado en {@code maximo}
     */
    public record Cupo(long usados, Integer maximo, int adicionales) {
        public boolean lleno() {
            return maximo != null && usados >= maximo;
        }
    }

    /**
     * El plan de un gimnasio y cuánto usa. Sin plan, {@code id} y {@code nombre} van en null.
     *
     * @param socios  los que tienen membresía vigente, no los registrados: a un socio que se fue no se le cuenta
     * @param modulos los del plan y los adicionales
     */
    public record PlanDelGimnasio(
            UUID id,
            String nombre,
            Cupo sucursales,
            Cupo personal,
            Cupo socios,
            List<ModuloPlan> modulos,
            List<ModuloPlan> modulosAdicionales
    ) {}

    /** Lo que ve el dueño en Configuración. Sin montos, como el aviso. */
    public record MiPlanResponse(
            PlanDelGimnasio plan,
            Estado estado,
            boolean enPrueba,
            LocalDate venceEl,
            Long diasRestantes
    ) {}

    public record ModulosResponse(List<ModuloPlan> modulos) {}
}
