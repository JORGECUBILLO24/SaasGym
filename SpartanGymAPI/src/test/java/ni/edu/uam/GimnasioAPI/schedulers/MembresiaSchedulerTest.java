package ni.edu.uam.GimnasioAPI.schedulers;

import ni.edu.uam.GimnasioAPI.services.VencimientoMembresiaService;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MembresiaSchedulerTest {

    @Mock private VencimientoMembresiaService vencimientoService;

    @InjectMocks
    private MembresiaScheduler scheduler;

    @AfterEach
    void restablecerReloj() {
        FechaNegocio.restablecer();
    }

    @Test
    void unaMembresiaQueFalla_noImpideQueSeProcesenLasDemas() {
        UUID rota = UUID.randomUUID();
        UUID sana1 = UUID.randomUUID();
        UUID sana2 = UUID.randomUUID();
        when(vencimientoService.pendientes(any())).thenReturn(List.of(rota, sana1, sana2));
        when(vencimientoService.vencer(eq(rota), any())).thenThrow(new RuntimeException("fila corrupta"));
        when(vencimientoService.vencer(eq(sana1), any())).thenReturn(true);
        when(vencimientoService.vencer(eq(sana2), any())).thenReturn(true);

        scheduler.verificarMembresiasVencidas();

        verify(vencimientoService).vencer(eq(sana1), any());
        verify(vencimientoService).vencer(eq(sana2), any());
    }

    @Test
    void siNoSePuedeConsultar_noRevientaElHiloDelScheduler() {
        when(vencimientoService.pendientes(any())).thenThrow(new RuntimeException("base caída"));

        scheduler.verificarMembresiasVencidas();

        verify(vencimientoService, never()).vencer(any(), any());
    }

    @Test
    void usaElDiaDelGimnasio_noElDelServidor() {
        // 14 dic 2026 a las 20:00 en Managua = 15 dic 02:00 UTC. Para el gimnasio sigue siendo
        // el 14: una membresía que vence el 14 todavía no debe procesarse.
        FechaNegocio.usarReloj(Clock.fixed(Instant.parse("2026-12-15T02:00:00Z"), ZoneId.of("America/Managua")));
        when(vencimientoService.pendientes(any())).thenReturn(List.of());

        scheduler.verificarMembresiasVencidas();

        verify(vencimientoService).pendientes(LocalDate.of(2026, 12, 14));
    }
}
