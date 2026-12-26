package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.AsistenciaRepository;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * El último día de la membresía el socio entra hasta el cierre, aunque el servidor (UTC) ya
 * esté en el día siguiente. Antes, desde las 18:00 hora de Managua la entrada lo marcaba
 * "Sin membresia".
 */
class AccesoUltimoDiaMembresiaTest {

    private final MembresiaSocioRepository membresias = mock(MembresiaSocioRepository.class);

    @AfterEach
    void restablecer() {
        FechaNegocio.restablecer();
    }

    @Test
    void aLasNueveDeLaNocheDelUltimoDia_elAccesoSigueVigente() {
        // 14 dic 21:00 en Managua = 15 dic 03:00 UTC.
        FechaNegocio.usarReloj(Clock.fixed(Instant.parse("2026-12-15T03:00:00Z"), ZoneId.of("America/Managua")));

        assertThat(decisionConVencimiento(LocalDate.of(2026, 12, 14)).estado()).isEqualTo("Permitido");
    }

    @Test
    void alDiaSiguiente_yaNoHayAcceso() {
        FechaNegocio.usarReloj(Clock.fixed(Instant.parse("2026-12-15T14:00:00Z"), ZoneId.of("America/Managua")));

        assertThat(decisionConVencimiento(LocalDate.of(2026, 12, 14)).estado()).isEqualTo("Sin membresia");
    }

    private AsistenciaService.DecisionAcceso decisionConVencimiento(LocalDate vence) {
        Usuario usuario = new Usuario();
        usuario.setActivo(true);
        Socio socio = new Socio();
        socio.setUsuarioId(UUID.randomUUID());
        socio.setUsuario(usuario);
        socio.setEstadoAcceso("Activo");
        MembresiaSocio membresia = new MembresiaSocio();
        membresia.setEstado("Activa");
        membresia.setFechaVencimiento(vence);
        when(membresias.findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa")).thenReturn(Optional.of(membresia));

        AsistenciaService servicio = new AsistenciaService(mock(AsistenciaRepository.class), mock(SocioRepository.class),
                mock(UsuarioRepository.class), membresias, new MemoryQrWebSessionStore(), new MockEnvironment(), mock(ni.edu.uam.GimnasioAPI.security.AlcanceSucursal.class, llamada -> true), mock(ClaveAccesoService.class));
        return servicio.decidirAcceso(socio);
    }
}
