package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.models.MovimientoFinanciero;
import ni.edu.uam.GimnasioAPI.models.Pago;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Una línea de Finanzas: un movimiento de caja o el cobro de una membresía, que no se copia a movimientos. */
public record MovimientoFinancieroResponse(
        UUID id,
        String concepto,
        BigDecimal monto,
        String tipo,
        String metodo,
        String categoria,
        String usuario,
        OffsetDateTime fechaTransaccion,
        /** PAGO se anula en Renovaciones, VENTA en Tienda y MANUAL en Finanzas. */
        String origen
) {
    public static MovimientoFinancieroResponse desde(MovimientoFinanciero m) {
        return new MovimientoFinancieroResponse(m.getId(), m.getConcepto(), m.getMonto(), m.getTipo(), m.getMetodo(),
                m.getCategoria(), m.getUsuario(), FechaNegocio.enElGimnasio(m.getFechaTransaccion()),
                m.getVentaId() == null ? "MANUAL" : "VENTA");
    }

    public static MovimientoFinancieroResponse desde(Pago p) {
        return new MovimientoFinancieroResponse(p.getId(),
                "Membresía de " + p.getSocio().getNombres() + " " + p.getSocio().getApellidos(),
                p.getMonto(), "ingreso", p.getMetodoPago(), "Membresía", p.getCobradoPor(),
                FechaNegocio.enElGimnasio(p.getFechaTransaccion()), "PAGO");
    }
}
