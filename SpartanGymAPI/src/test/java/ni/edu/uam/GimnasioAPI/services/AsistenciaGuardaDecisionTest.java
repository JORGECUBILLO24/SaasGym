package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.AsistenciaRequest;
import ni.edu.uam.GimnasioAPI.dto.AsistenciaResponse;
import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.AsistenciaRepository;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Cada entrada guarda la decisión de acceso de ese momento, para que la racha cuente solo las
 * permitidas. Antes se guardaba la entrada sin decisión y una rechazada también sumaba.
 */
class AsistenciaGuardaDecisionTest {

    private final AsistenciaRepository asistencias = mock(AsistenciaRepository.class);
    private final SocioRepository socios = mock(SocioRepository.class);
    private final MembresiaSocioRepository membresias = mock(MembresiaSocioRepository.class);
    private AsistenciaService servicio;
    private Socio socio;

    @BeforeEach
    void preparar() {
        FechaNegocio.usarReloj(Clock.fixed(Instant.parse("2026-12-20T15:00:00Z"), ZoneId.of("America/Managua")));
        Usuario usuario = new Usuario();
        usuario.setActivo(true);
        socio = new Socio();
        socio.setUsuarioId(UUID.randomUUID());
        socio.setUsuario(usuario);
        socio.setNombres("Ana");
        socio.setApellidos("López");
        socio.setEstadoAcceso("Activo");
        when(socios.findById(socio.getUsuarioId())).thenReturn(Optional.of(socio));
        when(asistencias.save(any())).thenAnswer(i -> i.getArgument(0));
        servicio = new AsistenciaService(asistencias, socios, mock(UsuarioRepository.class), membresias,
                new MemoryQrWebSessionStore(), new MockEnvironment(), mock(ni.edu.uam.GimnasioAPI.security.AlcanceSucursal.class, llamada -> true), mock(ClaveAccesoService.class));
    }

    @AfterEach
    void restablecer() {
        FechaNegocio.restablecer();
    }

    private AsistenciaRequest checkIn() {
        AsistenciaRequest request = new AsistenciaRequest();
        request.setIdSocio(socio.getUsuarioId());
        return request;
    }

    private void conMembresiaHasta(LocalDate vence) {
        MembresiaSocio membresia = new MembresiaSocio();
        membresia.setEstado("Activa");
        membresia.setFechaVencimiento(vence);
        when(membresias.findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa")).thenReturn(Optional.of(membresia));
    }

    @Test
    void conMembresiaVigenteLaEntradaQuedaPermitidaYCuenta() {
        conMembresiaHasta(LocalDate.of(2027, 1, 20));

        Asistencia guardada = servicio.registrarEntrada(checkIn());

        assertThat(guardada.getEstadoAcceso()).isEqualTo("Permitido");
        assertThat(guardada.contabilizable()).isTrue();
    }

    @Test
    void sinMembresiaLaEntradaQuedaRechazadaYNoCuenta() {
        when(membresias.findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa")).thenReturn(Optional.empty());

        AsistenciaResponse respuesta = servicio.registrarEntradaConDecision(checkIn());

        assertThat(respuesta.getEstado()).isEqualTo("Sin membresia");
        Asistencia guardada = servicio.registrarEntrada(checkIn());
        assertThat(guardada.getEstadoAcceso()).isEqualTo("Sin membresia");
        assertThat(guardada.contabilizable()).isFalse();
    }

    @Test
    void unSocioSuspendidoNoSumaAunqueTengaMembresia() {
        conMembresiaHasta(LocalDate.of(2027, 1, 20));
        socio.setEstadoAcceso("Suspendido");

        Asistencia guardada = servicio.registrarEntrada(checkIn());

        assertThat(guardada.getEstadoAcceso()).isEqualTo("Suspendido");
        assertThat(guardada.contabilizable()).isFalse();
    }

    @Test
    void elHistorialDevuelveLaDecisionGuardada() {
        Asistencia a = new Asistencia();
        a.setSocio(socio);
        a.setEstadoAcceso("Denegado");
        assertThat(AsistenciaResponse.desde(a).getEstado()).isEqualTo("Denegado");
    }
}
