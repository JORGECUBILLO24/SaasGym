package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Pago;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PagoRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.TipoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentMatchers.any;

class PagoConfirmacionTest {

    @Test
    void alPagarElPlanSiguienteProgramaElCambioYConservaLaMembresiaActual() {
        PagoRepository pagos = mock(PagoRepository.class);
        MembresiaSocioRepository membresias = mock(MembresiaSocioRepository.class);
        SocioRepository socios = mock(SocioRepository.class);
        TipoMembresia planSiguiente = new TipoMembresia();
        planSiguiente.setId(8);
        planSiguiente.setNombre("Plan Plus");
        planSiguiente.setDuracionDias(30);
        planSiguiente.setPrecio(new BigDecimal("25.00"));
        Socio socio = new Socio();
        socio.setUsuarioId(UUID.randomUUID());
        socio.setEstadoAcceso("Activo");
        socio.setTipoMembresiaSiguiente(planSiguiente);
        MembresiaSocio actual = new MembresiaSocio();
        actual.setSocio(socio);
        actual.setEstado("Activa");
        actual.setFechaVencimiento(LocalDate.now().plusDays(5));
        when(membresias.findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa"))
                .thenReturn(Optional.of(actual));
        when(membresias.findFirstBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Programada"))
                .thenReturn(Optional.empty());
        when(pagos.save(any(Pago.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(membresias.save(any(MembresiaSocio.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        ConfiguracionAppService configuracion = mock(ConfiguracionAppService.class);
        when(configuracion.obtener()).thenReturn(Map.of("taxRate", "0"));

        PagoService servicio = new PagoService(
                socios, mock(TipoMembresiaRepository.class), pagos, membresias,
                mock(UsuarioRepository.class), mock(PersonalRepository.class), configuracion, mock(RachaService.class));
        servicio.activarMembresiaPagada(socio, planSiguiente, "Efectivo", planSiguiente.getPrecio());

        assertThat(actual.getEstado()).isEqualTo("Activa");
        verify(membresias, never()).saveAndFlush(actual);
        var captor = org.mockito.ArgumentCaptor.forClass(MembresiaSocio.class);
        verify(membresias).save(captor.capture());
        MembresiaSocio nueva = captor.getValue();
        assertThat(nueva.getEstado()).isEqualTo("Programada");
        assertThat(nueva.getFechaInicio()).isEqualTo(actual.getFechaVencimiento().plusDays(1));
        assertThat(nueva.getFechaVencimiento()).isEqualTo(actual.getFechaVencimiento().plusDays(30));
        assertThat(socio.getTipoMembresiaSiguiente()).isNull();
        verify(socios).save(socio);
    }

    @Test
    void confirmaPagoYPendienteDeMembresia() {
        PagoRepository pagos = mock(PagoRepository.class);
        MembresiaSocioRepository membresias = mock(MembresiaSocioRepository.class);
        SocioRepository socios = mock(SocioRepository.class);

        UUID idPago = UUID.randomUUID();
        UUID idSocio = UUID.randomUUID();
        Pago pago = new Pago();
        pago.setId(idPago);
        pago.setEstado("Pendiente");

        Socio socio = new Socio();
        socio.setUsuarioId(idSocio);
        socio.setEstadoAcceso("Inactivo");

        MembresiaSocio membresia = new MembresiaSocio();
        membresia.setId(UUID.randomUUID());
        membresia.setSocio(socio);
        membresia.setEstado("Pendiente");

        when(pagos.findByIdForUpdate(idPago)).thenReturn(Optional.of(pago));
        when(membresias.findByPagoId(idPago)).thenReturn(Optional.of(membresia));
        when(membresias.findBySocioUsuarioIdAndEstado(idSocio, "Activa")).thenReturn(Optional.empty());

        PagoService servicio = new PagoService(
                socios, mock(TipoMembresiaRepository.class), pagos, membresias,
                mock(UsuarioRepository.class), mock(PersonalRepository.class), mock(ConfiguracionAppService.class), mock(RachaService.class));

        servicio.confirmarPago(idPago);

        assertThat(pago.getEstado()).isEqualTo("Confirmado");
        assertThat(membresia.getEstado()).isEqualTo("Activa");
        assertThat(socio.getEstadoAcceso()).isEqualTo("Activo");
        verify(pagos).save(pago);
        verify(membresias).save(membresia);
        verify(socios).save(socio);
    }
}
