package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.FacturaMembresiaResponse;
import ni.edu.uam.GimnasioAPI.dto.PagoRequest;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Pago;
import ni.edu.uam.GimnasioAPI.models.RecompensaRacha;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PagoRepository;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.TipoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** El descuento por racha se aplica en cada renovación cobrada en mostrador, mientras dure la racha. */
class PagoDescuentoRachaTest {

    private final SocioRepository socios = mock(SocioRepository.class);
    private final TipoMembresiaRepository tipos = mock(TipoMembresiaRepository.class);
    private final PagoRepository pagos = mock(PagoRepository.class);
    private final MembresiaSocioRepository membresias = mock(MembresiaSocioRepository.class);
    private final ConfiguracionAppService configuracion = mock(ConfiguracionAppService.class);
    private final RachaService rachas = mock(RachaService.class);
    private PagoService servicio;
    private Socio socio;

    @BeforeEach
    void preparar() {
        socio = new Socio();
        socio.setUsuarioId(UUID.randomUUID());
        socio.setNombres("Ana");
        socio.setApellidos("López");
        socio.setEstadoAcceso("Activo");
        TipoMembresia mensual = new TipoMembresia();
        mensual.setId(1);
        mensual.setNombre("Mensual");
        mensual.setDuracionDias(30);
        mensual.setPrecio(new BigDecimal("1150.00"));
        when(socios.findById(socio.getUsuarioId())).thenReturn(Optional.of(socio));
        when(tipos.findById(1)).thenReturn(Optional.of(mensual));
        when(membresias.findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa")).thenReturn(Optional.empty());
        when(membresias.findFirstBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Programada")).thenReturn(Optional.empty());
        when(pagos.save(any(Pago.class))).thenAnswer(i -> i.getArgument(0));
        when(membresias.save(any(MembresiaSocio.class))).thenAnswer(i -> i.getArgument(0));
        when(configuracion.obtener()).thenReturn(Map.of("taxRate", "15"));
        servicio = new PagoService(socios, tipos, pagos, membresias, mock(UsuarioRepository.class),
                mock(PersonalRepository.class), configuracion, rachas);
    }

    private PagoRequest renovacion() {
        PagoRequest request = new PagoRequest();
        request.setIdSocio(socio.getUsuarioId());
        request.setIdTipoMembresia(1);
        request.setMetodoPago("Efectivo");
        return request;
    }

    private static RecompensaRacha descuento(int dias, int porcentaje, String titulo) {
        RecompensaRacha r = new RecompensaRacha();
        r.setDias(dias);
        r.setTipo("DESCUENTO");
        r.setPorcentaje(porcentaje);
        r.setTitulo(titulo);
        return r;
    }

    @Test
    void conDescuentoGanadoSeCobraElPrecioConDescuento() {
        when(rachas.descuentoVigente(socio.getUsuarioId())).thenReturn(Optional.of(descuento(15, 10, "10 % en tu mensualidad")));

        FacturaMembresiaResponse factura = servicio.registrarPagoYMembresia(renovacion());

        assertThat(factura.getPrecioLista()).isEqualByComparingTo("1150.00");
        assertThat(factura.getDescuento()).isEqualByComparingTo("115.00");
        assertThat(factura.getDescuentoPorcentaje()).isEqualTo(10);
        assertThat(factura.getDescuentoMotivo()).isEqualTo("10 % en tu mensualidad");
        assertThat(factura.getTotal()).isEqualByComparingTo("1035.00");
        // El IVA se desglosa sobre lo cobrado: subtotal + impuesto = total.
        assertThat(factura.getSubtotal().add(factura.getImpuesto())).isEqualByComparingTo("1035.00");

        ArgumentCaptor<Pago> pago = ArgumentCaptor.forClass(Pago.class);
        verify(pagos).save(pago.capture());
        assertThat(pago.getValue().getMonto()).isEqualByComparingTo("1035.00");
        assertThat(pago.getValue().getDescuentoMonto()).isEqualByComparingTo("115.00");
        assertThat(pago.getValue().getDescuentoPorcentaje()).isEqualTo(10);
    }

    @Test
    void sinDescuentoSeCobraElPrecioCompleto() {
        when(rachas.descuentoVigente(socio.getUsuarioId())).thenReturn(Optional.empty());

        FacturaMembresiaResponse factura = servicio.registrarPagoYMembresia(renovacion());

        assertThat(factura.getTotal()).isEqualByComparingTo("1150.00");
        assertThat(factura.getDescuento()).isNull();
        assertThat(factura.getPrecioLista()).isNull();
        ArgumentCaptor<Pago> pago = ArgumentCaptor.forClass(Pago.class);
        verify(pagos).save(pago.capture());
        assertThat(pago.getValue().getDescuentoMonto()).isNull();
    }

    @Test
    void elDescuentoRedondeaACentavos() {
        var d = PagoService.DescuentoRacha.de(new BigDecimal("333.33"), 15, "15 %");
        assertThat(d.monto()).isEqualByComparingTo("50.00");
        assertThat(d.total()).isEqualByComparingTo("283.33");
    }
}
