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
        OffsetDateTime fechaTransaccion,
        String numeroFactura,
        String cobradoPor,
        OffsetDateTime anuladoEn,
        String anuladoPor,
        String anuladoMotivo
) {
    public static PagoOperacionResponse desde(Pago pago) {
        return desde(pago, true);
    }

    /** Al socio no se le da el correo del personal. */
    public static PagoOperacionResponse desde(Pago pago, boolean paraPersonal) {
        return new PagoOperacionResponse(
                pago.getId(),
                pago.getSocio().getUsuarioId(),
                pago.getSocio().getNombres() + " " + pago.getSocio().getApellidos(),
                pago.getMonto(),
                pago.getMetodoPago(),
                pago.getEstado(),
                FechaNegocio.enElGimnasio(pago.getFechaTransaccion()),
                pago.getNumeroFactura(),
                paraPersonal ? pago.getCobradoPor() : null,
                FechaNegocio.enElGimnasio(pago.getAnuladoEn()),
                paraPersonal ? pago.getAnuladoPor() : null,
                pago.getAnuladoMotivo()
        );
    }
}
