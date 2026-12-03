package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.models.Pago;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record PagoOperacionResponse(
        UUID id,
        UUID socioId,
        String socio,
        BigDecimal monto,
        String metodoPago,
        String estado,
        LocalDateTime fechaTransaccion
) {
    public static PagoOperacionResponse desde(Pago pago) {
        return new PagoOperacionResponse(
                pago.getId(),
                pago.getSocio().getUsuarioId(),
                pago.getSocio().getNombres() + " " + pago.getSocio().getApellidos(),
                pago.getMonto(),
                pago.getMetodoPago(),
                pago.getEstado(),
                pago.getFechaTransaccion()
        );
    }
}
