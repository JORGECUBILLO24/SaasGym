package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.models.Pago;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

import java.math.BigDecimal;
import java.util.UUID;
import java.time.OffsetDateTime;

public record PagoOperacionResponse(
        UUID id,
        UUID socioId,
        String socio,
        BigDecimal monto,
        String metodoPago,
        String estado,
        OffsetDateTime fechaTransaccion
) {
    public static PagoOperacionResponse desde(Pago pago) {
        return new PagoOperacionResponse(
                pago.getId(),
                pago.getSocio().getUsuarioId(),
                pago.getSocio().getNombres() + " " + pago.getSocio().getApellidos(),
                pago.getMonto(),
                pago.getMetodoPago(),
                pago.getEstado(),
                FechaNegocio.enElGimnasio(pago.getFechaTransaccion())
        );
    }
}
