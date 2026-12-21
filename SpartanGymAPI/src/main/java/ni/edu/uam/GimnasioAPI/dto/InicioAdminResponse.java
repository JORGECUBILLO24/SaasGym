package ni.edu.uam.GimnasioAPI.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Inicio del administrador: el mes en curso (calendario del gimnasio), cómo va contra el mismo
 * tramo del mes anterior, la renovación de los últimos 30 días y lo que espera a recepción.
 * No reemplaza al resumen de Reportes, que sigue con los totales históricos.
 */
@Data
@Builder
public class InicioAdminResponse {
    /** Pagos confirmados + movimientos de ingreso desde el día 1 del mes hasta hoy. */
    private BigDecimal ingresosMes;
    /** Movimientos de gasto del mismo periodo. */
    private BigDecimal gastosMes;
    /** (ingresos − gastos) / ingresos del mes, en %; 0 si no hubo ingresos. */
    private double margenMes;

    /** Ingresos del día 1 al mismo día del mes anterior (o a su último día si es más corto). */
    private BigDecimal ingresosTramoAnterior;
    private LocalDate inicioTramoAnterior;
    private LocalDate finTramoAnterior;
    /** Cambio % contra el tramo anterior; null si el tramo anterior fue 0 (sin datos). */
    private Double variacionIngresos;

    /** Socios con una membresía que venció en los últimos 30 días (sin contar hoy). */
    private long sociosConVencimiento;
    /** De esos, los que ya tienen una membresía nueva vigente o programada. */
    private long sociosRenovados;
    /** sociosRenovados / sociosConVencimiento, en %; null si nadie venció en el periodo. */
    private Double tasaRenovacion;

    /** Transferencias de membresía reportadas desde la app, en espera de validar. */
    private long transferenciasPorValidar;
    /** Pedidos de la app que el socio aún no pasa a pagar y retirar (sin los vencidos). */
    private long pedidosPorRetirar;
}
