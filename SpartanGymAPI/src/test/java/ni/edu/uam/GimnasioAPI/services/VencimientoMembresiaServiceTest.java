package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VencimientoMembresiaServiceTest {

    private static final LocalDate HOY = LocalDate.of(2026, 12, 14);
    private static final UUID GIMNASIO = UUID.randomUUID();

    @Mock private MembresiaSocioRepository membresiaRepository;
    @Mock private SocioRepository socioRepository;
    @Mock private NotificacionService notificacionService;

    @InjectMocks
    private VencimientoMembresiaService servicio;

    private MembresiaSocio membresiaDe(String nombre, String estadoAcceso) {
        Usuario usuario = new Usuario();
        usuario.setEmail(nombre + "@ejemplo.com");
        Socio socio = new Socio();
        socio.setUsuarioId(UUID.randomUUID());
        socio.setUsuario(usuario);
        socio.setNombres(nombre);
        socio.setApellidos("Apellido");
        socio.setEstadoAcceso(estadoAcceso);
        MembresiaSocio membresia = new MembresiaSocio();
        membresia.setId(UUID.randomUUID());
        membresia.setSocio(socio);
        membresia.setEstado("Vencida");
        return membresia;
    }

    @Test
    void venceBloqueaElAccesoYAvisaAlSocio() {
        MembresiaSocio membresia = membresiaDe("Ana", "Activo");
        when(membresiaRepository.marcarVencida(membresia.getId(), HOY)).thenReturn(1);
        when(membresiaRepository.findById(membresia.getId())).thenReturn(Optional.of(membresia));

        assertTrue(servicio.vencer(GIMNASIO, membresia.getId(), HOY));

        assertEquals("Inactivo", membresia.getSocio().getEstadoAcceso());
        verify(socioRepository).save(membresia.getSocio());
        verify(notificacionService).registrarNotificacion(any(), eq("alerta"), anyString(), anyString());
        verify(notificacionService).enviarCorreoVencimiento(GIMNASIO, "Ana@ejemplo.com", "Ana");
    }

    @Test
    void siOtraReplicaYaLaVencio_noRepiteNadaNiAvisaDosVeces() {
        UUID id = UUID.randomUUID();
        when(membresiaRepository.marcarVencida(id, HOY)).thenReturn(0);

        assertFalse(servicio.vencer(GIMNASIO, id, HOY));

        verify(membresiaRepository, never()).findById(any());
        verifyNoInteractions(socioRepository, notificacionService);
    }

    @Test
    void unaSuspensionAdministrativaSeMantiene() {
        MembresiaSocio membresia = membresiaDe("Beto", "Suspendido");
        when(membresiaRepository.marcarVencida(membresia.getId(), HOY)).thenReturn(1);
        when(membresiaRepository.findById(membresia.getId())).thenReturn(Optional.of(membresia));

        servicio.vencer(GIMNASIO, membresia.getId(), HOY);

        assertEquals("Suspendido", membresia.getSocio().getEstadoAcceso());
        verify(socioRepository, never()).save(any());
    }

    @Test
    void conRenovacionProgramada_laActivaSinCortarElAccesoNiAvisarVencimiento() {
        MembresiaSocio vieja = membresiaDe("Carla", "Activo");
        MembresiaSocio programada = new MembresiaSocio();
        programada.setId(UUID.randomUUID());
        programada.setSocio(vieja.getSocio());
        programada.setEstado("Programada");
        programada.setFechaInicio(HOY);
        when(membresiaRepository.marcarVencida(vieja.getId(), HOY)).thenReturn(1);
        when(membresiaRepository.findById(vieja.getId())).thenReturn(Optional.of(vieja));
        when(membresiaRepository.findFirstBySocioUsuarioIdAndEstadoAndFechaInicioLessThanEqual(
                vieja.getSocio().getUsuarioId(), "Programada", HOY)).thenReturn(Optional.of(programada));

        assertTrue(servicio.vencer(GIMNASIO, vieja.getId(), HOY));

        assertEquals("Activa", programada.getEstado());
        assertEquals("Activo", vieja.getSocio().getEstadoAcceso());
        verify(membresiaRepository).saveAndFlush(programada);
        verifyNoInteractions(notificacionService);
    }
}
