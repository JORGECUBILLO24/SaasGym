package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.FacturaMembresiaResponse;
import ni.edu.uam.GimnasioAPI.dto.SolicitudPagoResponse;
import ni.edu.uam.GimnasioAPI.dto.SolicitudTransferenciaRequest;
import ni.edu.uam.GimnasioAPI.models.CuentaBancaria;
import ni.edu.uam.GimnasioAPI.models.RecompensaRacha;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.SolicitudPagoMembresia;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.CuentaBancariaRepository;
import ni.edu.uam.GimnasioAPI.repositories.PagoRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SolicitudPagoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.repositories.TipoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** El socio que transfiere desde la app paga el precio con su descuento por racha, igual que en mostrador. */
class TransferenciaDescuentoRachaTest {

    private final SolicitudPagoMembresiaRepository solicitudes = mock(SolicitudPagoMembresiaRepository.class);
    private final CuentaBancariaRepository cuentas = mock(CuentaBancariaRepository.class);
    private final TipoMembresiaRepository tipos = mock(TipoMembresiaRepository.class);
    private final SocioRepository socios = mock(SocioRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final PagoService pagoService = mock(PagoService.class);
    private final AlcanceSucursal alcance = mock(AlcanceSucursal.class);
    private final RachaService rachas = mock(RachaService.class);
    private TransferenciaService servicio;
    private Socio socio;
    private TipoMembresia mensual;
    private CuentaBancaria cuenta;

    @BeforeEach
    void preparar() {
        Usuario usuario = new Usuario();
        usuario.setId(UUID.randomUUID());
        usuario.setEmail("socio@ejemplo.com");
        socio = new Socio();
        socio.setUsuarioId(usuario.getId());
        socio.setUsuario(usuario);
        mensual = new TipoMembresia();
        mensual.setId(1);
        mensual.setNombre("Mensual");
        mensual.setPrecio(new BigDecimal("1150.00"));
        cuenta = new CuentaBancaria();
        cuenta.setId(UUID.randomUUID());
        cuenta.setActiva(true);
        cuenta.setBanco("BAC");
        when(usuarios.findByEmailIgnoreCase("socio@ejemplo.com")).thenReturn(Optional.of(usuario));
        when(socios.findById(usuario.getId())).thenReturn(Optional.of(socio));
        when(tipos.findById(1)).thenReturn(Optional.of(mensual));
        when(cuentas.findById(cuenta.getId())).thenReturn(Optional.of(cuenta));
        when(solicitudes.save(any())).thenAnswer(i -> i.getArgument(0));
        servicio = new TransferenciaService(solicitudes, cuentas, tipos, socios, usuarios, mock(PagoRepository.class),
                pagoService, mock(NotificacionService.class), alcance, rachas);
    }

    private SolicitudTransferenciaRequest transferencia() {
        SolicitudTransferenciaRequest r = new SolicitudTransferenciaRequest();
        r.setTipoMembresiaId(1);
        r.setCuentaBancariaId(cuenta.getId());
        r.setReferencia("ABC123");
        return r;
    }

    private static RecompensaRacha diezPorCiento() {
        RecompensaRacha r = new RecompensaRacha();
        r.setDias(15);
        r.setTipo("DESCUENTO");
        r.setPorcentaje(10);
        r.setTitulo("10 % en tu mensualidad");
        return r;
    }

    @Test
    void conDescuentoLaSolicitudPideElPrecioConDescuento() {
        when(rachas.descuentoVigente(socio.getUsuarioId())).thenReturn(Optional.of(diezPorCiento()));

        SolicitudPagoResponse r = servicio.solicitar("socio@ejemplo.com", transferencia());

        assertThat(r.getMonto()).isEqualByComparingTo("1035.00");
        assertThat(r.getDescuentoPorcentaje()).isEqualTo(10);
        assertThat(r.getDescuento()).isEqualByComparingTo("115.00");
    }

    @Test
    void sinDescuentoPideElPrecioDelPlan() {
        when(rachas.descuentoVigente(socio.getUsuarioId())).thenReturn(Optional.empty());

        SolicitudPagoResponse r = servicio.solicitar("socio@ejemplo.com", transferencia());

        assertThat(r.getMonto()).isEqualByComparingTo("1150.00");
        assertThat(r.getDescuentoPorcentaje()).isNull();
    }

    @Test
    void alAprobarSeRegistraElDescuentoConElQueSeReporto() {
        SolicitudPagoMembresia s = new SolicitudPagoMembresia();
        s.setId(UUID.randomUUID());
        s.setSocio(socio);
        s.setTipoMembresia(mensual);
        s.setCuentaBancaria(cuenta);
        s.setReferencia("ABC123");
        s.setEstado(SolicitudPagoMembresia.PENDIENTE);
        s.setMonto(new BigDecimal("1035.00"));
        s.setDescuentoPorcentaje(10);
        s.setDescuentoMonto(new BigDecimal("115.00"));
        s.setDescuentoMotivo("10 % en tu mensualidad");
        Usuario recepcion = new Usuario();
        recepcion.setEmail("recepcion@ejemplo.com");
        when(usuarios.findByEmailIgnoreCase("recepcion@ejemplo.com")).thenReturn(Optional.of(recepcion));
        when(solicitudes.findByIdForUpdate(s.getId())).thenReturn(Optional.of(s));
        when(alcance.alcanzaSocio(recepcion, socio)).thenReturn(true);
        when(pagoService.activarMembresiaPagada(eq(socio), eq(mensual), eq("Transferencia"), any(BigDecimal.class), any()))
                .thenReturn(FacturaMembresiaResponse.builder().id(UUID.randomUUID())
                        .fechaInicio(LocalDate.of(2026, 12, 20)).fechaVencimiento(LocalDate.of(2027, 1, 19)).build());

        servicio.aprobar(s.getId(), new UsernamePasswordAuthenticationToken("recepcion@ejemplo.com", null, List.of()));

        ArgumentCaptor<PagoService.DescuentoRacha> descuento = ArgumentCaptor.forClass(PagoService.DescuentoRacha.class);
        verify(pagoService).activarMembresiaPagada(eq(socio), eq(mensual), eq("Transferencia"),
                eq(new BigDecimal("1035.00")), descuento.capture());
        assertThat(descuento.getValue().precioLista()).isEqualByComparingTo("1150.00");
        assertThat(descuento.getValue().monto()).isEqualByComparingTo("115.00");
        assertThat(descuento.getValue().porcentaje()).isEqualTo(10);
    }
}
