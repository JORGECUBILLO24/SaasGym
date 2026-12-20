package ni.edu.uam.GimnasioAPI.dto;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
public class FacturaMembresiaResponse {
    private UUID id;
    private String numeroFactura;
    private UUID socioId;
    private String socio;
    private String tipoMembresia;
    private BigDecimal subtotal;
    private BigDecimal impuesto;
    private BigDecimal total;
    /** Precio del plan antes del descuento por racha; null si no hubo descuento. */
    private BigDecimal precioLista;
    /** Monto descontado por racha; null si no hubo descuento. */
    private BigDecimal descuento;
    private Integer descuentoPorcentaje;
    /** Recompensa que dio el descuento, por ejemplo «10 % en tu mensualidad». */
    private String descuentoMotivo;
    private String metodoPago;
    private LocalDate fechaInicio;
    private LocalDate fechaVencimiento;
    private LocalDateTime fechaTransaccion;
}
