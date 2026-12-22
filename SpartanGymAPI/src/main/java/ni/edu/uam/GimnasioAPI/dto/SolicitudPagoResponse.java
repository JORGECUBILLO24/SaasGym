package ni.edu.uam.GimnasioAPI.dto;

import lombok.Builder;
import lombok.Data;
import ni.edu.uam.GimnasioAPI.models.SolicitudPagoMembresia;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

import java.math.BigDecimal;
import java.util.UUID;
import java.time.OffsetDateTime;

@Data
@Builder
public class SolicitudPagoResponse {
    private UUID id;
    private UUID socioId;
    private String socio;
    private String sucursal;
    private Integer tipoMembresiaId;
    private String tipoMembresia;
    private BigDecimal monto;
    /** Descuento por racha incluido en monto (null si no hubo). */
    private Integer descuentoPorcentaje;
    private BigDecimal descuento;
    private String descuentoMotivo;
    private UUID cuentaBancariaId;
    private String banco;
    private String tipoCuenta;
    private String numeroCuenta;
    private String moneda;
    private String referencia;
    private String comprobanteUrl;
    private String estado;
    private String motivoRechazo;
    private OffsetDateTime fechaCreacion;
    private OffsetDateTime fechaRevision;
    private String revisadoPor;
    private String numeroFactura;

    public static SolicitudPagoResponse desde(SolicitudPagoMembresia s, boolean conComprobante) {
        return SolicitudPagoResponse.builder()
                .id(s.getId())
                .socioId(s.getSocio().getUsuarioId())
                .socio(s.getSocio().getNombres() + " " + s.getSocio().getApellidos())
                .sucursal(s.getSocio().getSucursal() != null ? s.getSocio().getSucursal().getNombre() : null)
                .tipoMembresiaId(s.getTipoMembresia().getId())
                .tipoMembresia(s.getTipoMembresia().getNombre())
                .monto(s.getMonto())
                .descuentoPorcentaje(s.getDescuentoPorcentaje())
                .descuento(s.getDescuentoMonto())
                .descuentoMotivo(s.getDescuentoMotivo())
                .cuentaBancariaId(s.getCuentaBancaria().getId())
                .banco(s.getCuentaBancaria().getBanco())
                .tipoCuenta(s.getCuentaBancaria().getTipoCuenta())
                .numeroCuenta(s.getCuentaBancaria().getNumeroCuenta())
                .moneda(s.getCuentaBancaria().getMoneda())
                .referencia(s.getReferencia())
                .comprobanteUrl(conComprobante ? s.getComprobanteUrl() : null)
                .estado(s.getEstado())
                .motivoRechazo(s.getMotivoRechazo())
                .fechaCreacion(FechaNegocio.enElGimnasio(s.getFechaCreacion()))
                .fechaRevision(FechaNegocio.enElGimnasio(s.getFechaRevision()))
                .revisadoPor(s.getRevisadoPor())
                .numeroFactura(s.getPago() != null ? s.getPago().getNumeroFactura() : null)
                .build();
    }
}
