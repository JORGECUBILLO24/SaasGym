package ni.edu.uam.GimnasioAPI.schedulers;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Notificacion;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.services.TenantLookupService;
import ni.edu.uam.GimnasioAPI.services.VencimientoMembresiaService;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MembresiaSchedulerTest {

    // 14 dic 2026 a las 20:00 en Managua = 15 dic 02:00 UTC: para el gimnasio sigue siendo el 14.
    private static final Instant AHORA = Instant.parse("2026-12-15T02:00:00Z");
    private static final LocalDate HOY = LocalDate.of(2026, 12, 14);

    @Mock private VencimientoMembresiaService vencimientoService;
    @Mock private MembresiaSocioRepository membresiaRepository;
    @Mock private NotificacionRepository notificacionRepository;
    @Mock private NotificacionService notificacionService;
    @Mock private TenantLookupService tenantLookupService;
    @Mock private PlatformTransactionManager transactionManager;

    @InjectMocks
    private MembresiaScheduler scheduler;
    private final UUID gimnasioId = UUID.randomUUID();

    @BeforeEach
    void preparar() {
        FechaNegocio.usarReloj(Clock.fixed(AHORA, ZoneId.of("America/Managua")));
        when(tenantLookupService.listarGimnasiosActivos()).thenReturn(List.of(gimnasioId));
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
        FechaNegocio.restablecer();
    }

    private Socio socioValido(String nombre) {
        Usuario usuario = new Usuario();
        usuario.setId(UUID.randomUUID());
        usuario.setEmail(nombre + "@ejemplo.com");
        Socio socio = new Socio();
        socio.setUsuarioId(UUID.randomUUID());
        socio.setUsuario(usuario);
        socio.setNombres(nombre);
        socio.setApellidos("Apellido");
        return socio;
    }

    private MembresiaSocio membresiaCon(Socio socio, LocalDate fechaVencimiento) {
        MembresiaSocio membresia = new MembresiaSocio();
        membresia.setId(UUID.randomUUID());
        membresia.setSocio(socio);
        membresia.setEstado("Activa");
        membresia.setFechaVencimiento(fechaVencimiento);
        return membresia;
    }

    private String mensajeAviso(LocalDate fechaVencimiento) {
        return "Tu membresía vence el " + fechaVencimiento.format(DateTimeFormatter.ofPattern("dd/MM"))
                + ". Renuévala en recepción";
    }

    // ─── Vencimiento ────────────────────────────────────────────────────────

    @Test
    void unaMembresiaQueFalla_noImpideQueSeProcesenLasDemas() {
        UUID rota = UUID.randomUUID();
        UUID sana1 = UUID.randomUUID();
        UUID sana2 = UUID.randomUUID();
        when(vencimientoService.pendientes(HOY)).thenReturn(List.of(rota, sana1, sana2));
        when(vencimientoService.vencer(gimnasioId, rota, HOY)).thenThrow(new RuntimeException("fila corrupta"));
        when(vencimientoService.vencer(gimnasioId, sana1, HOY)).thenReturn(true);
        when(vencimientoService.vencer(gimnasioId, sana2, HOY)).thenReturn(true);

        scheduler.verificarMembresiasVencidas();

        verify(vencimientoService).vencer(gimnasioId, sana1, HOY);
        verify(vencimientoService).vencer(gimnasioId, sana2, HOY);
    }

    @Test
    void usaElDiaDelGimnasio_noElDelServidor() {
        when(vencimientoService.pendientes(any())).thenReturn(List.of());

        scheduler.verificarMembresiasVencidas();

        // El servidor (UTC) ya está en el 15; el gimnasio sigue en el 14.
        verify(vencimientoService).pendientes(HOY);
    }

    @Test
    void cadaGimnasioSeVenceBajoSuTenant() {
        UUID otroGimnasioId = UUID.randomUUID();
        when(tenantLookupService.listarGimnasiosActivos()).thenReturn(List.of(gimnasioId, otroGimnasioId));
        List<UUID> tenantsConsultados = new ArrayList<>();
        when(vencimientoService.pendientes(HOY)).thenAnswer(inv -> {
            tenantsConsultados.add(TenantContext.requireTenantId());
            return List.of();
        });

        scheduler.verificarMembresiasVencidas();

        assertEquals(List.of(gimnasioId, otroGimnasioId), tenantsConsultados);
    }

    @Test
    void siUnGimnasioFalla_losDemasSiguen() {
        UUID otroGimnasioId = UUID.randomUUID();
        UUID membresia = UUID.randomUUID();
        when(tenantLookupService.listarGimnasiosActivos()).thenReturn(List.of(gimnasioId, otroGimnasioId));
        when(vencimientoService.pendientes(HOY)).thenAnswer(inv -> {
            if (TenantContext.requireTenantId().equals(gimnasioId)) throw new RuntimeException("base caída");
            return List.of(membresia);
        });

        scheduler.verificarMembresiasVencidas();

        verify(vencimientoService).vencer(otroGimnasioId, membresia, HOY);
    }

    // ─── Aviso de próximo vencimiento ───────────────────────────────────────

    @Test
    void membresiaQueVenceEnTresDias_recibeAvisoPersonalYCorreo() {
        LocalDate fechaVencimiento = HOY.plusDays(3);
        Socio socio = socioValido("Ana");
        MembresiaSocio membresia = membresiaCon(socio, fechaVencimiento);
        String mensaje = mensajeAviso(fechaVencimiento);
        when(membresiaRepository.findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc("Activa", fechaVencimiento))
                .thenReturn(List.of(membresia));

        scheduler.notificarMembresiasPorVencer();

        verify(notificacionService).registrarNotificacion(
                socio.getUsuario(), "VENCIMIENTO", "Membresía próxima a vencer", mensaje);
        verify(notificacionService).enviarCorreoProximoVencimiento(
                gimnasioId, socio.getUsuario().getEmail(), "Ana", fechaVencimiento);
    }

    @Test
    void avisoDeVencimiento_mencionaElPlanSiguienteElegido() {
        LocalDate fechaVencimiento = HOY.plusDays(3);
        Socio socio = socioValido("Ana");
        TipoMembresia plan = new TipoMembresia();
        plan.setNombre("Plan Plus");
        socio.setTipoMembresiaSiguiente(plan);
        MembresiaSocio membresia = membresiaCon(socio, fechaVencimiento);
        String mensaje = "Tu membresía vence el " + fechaVencimiento.format(DateTimeFormatter.ofPattern("dd/MM"))
                + ". El plan elegido para el próximo período es Plan Plus. Renuévala en recepción";
        when(membresiaRepository.findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc("Activa", fechaVencimiento))
                .thenReturn(List.of(membresia));

        scheduler.notificarMembresiasPorVencer();

        verify(notificacionService).registrarNotificacion(
                socio.getUsuario(), "VENCIMIENTO", "Membresía próxima a vencer", mensaje);
    }

    @Test
    void alEjecutarseDosVeces_creaUnSoloAvisoYEnviaUnCorreo() {
        LocalDate fechaVencimiento = HOY.plusDays(3);
        Socio socio = socioValido("Ana");
        MembresiaSocio membresia = membresiaCon(socio, fechaVencimiento);
        String mensaje = mensajeAviso(fechaVencimiento);
        AtomicBoolean avisoPersistido = new AtomicBoolean();
        when(membresiaRepository.findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc("Activa", fechaVencimiento))
                .thenReturn(List.of(membresia));
        when(notificacionRepository.existsByUsuarioIdAndTipoAndMensaje(socio.getUsuario().getId(), "VENCIMIENTO", mensaje))
                .thenAnswer(inv -> avisoPersistido.get());
        doAnswer(inv -> {
            avisoPersistido.set(true);
            return new Notificacion();
        }).when(notificacionService).registrarNotificacion(any(), anyString(), anyString(), anyString());

        scheduler.notificarMembresiasPorVencer();
        scheduler.notificarMembresiasPorVencer();

        verify(notificacionService, times(1)).registrarNotificacion(
                socio.getUsuario(), "VENCIMIENTO", "Membresía próxima a vencer", mensaje);
        verify(notificacionService, times(1)).enviarCorreoProximoVencimiento(
                gimnasioId, socio.getUsuario().getEmail(), "Ana", fechaVencimiento);
    }

    @Test
    void cadaGimnasioNotificaSoloBajoSuTenant() {
        UUID otroGimnasioId = UUID.randomUUID();
        Socio socioA = socioValido("SocioA");
        Socio socioB = socioValido("SocioB");
        MembresiaSocio membresiaA = membresiaCon(socioA, HOY.plusDays(3));
        MembresiaSocio membresiaB = membresiaCon(socioB, HOY.plusDays(3));
        List<UUID> gimnasiosAlRegistrar = new ArrayList<>();
        when(tenantLookupService.listarGimnasiosActivos()).thenReturn(List.of(gimnasioId, otroGimnasioId));
        when(membresiaRepository.findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc("Activa", HOY.plusDays(3)))
                .thenAnswer(inv -> TenantContext.requireTenantId().equals(gimnasioId) ? List.of(membresiaA) : List.of(membresiaB));
        doAnswer(inv -> {
            gimnasiosAlRegistrar.add(TenantContext.requireTenantId());
            return new Notificacion();
        }).when(notificacionService).registrarNotificacion(any(), anyString(), anyString(), anyString());

        scheduler.notificarMembresiasPorVencer();

        assertEquals(List.of(gimnasioId, otroGimnasioId), gimnasiosAlRegistrar);
        verify(notificacionService).enviarCorreoProximoVencimiento(
                gimnasioId, socioA.getUsuario().getEmail(), "SocioA", membresiaA.getFechaVencimiento());
        verify(notificacionService).enviarCorreoProximoVencimiento(
                otroGimnasioId, socioB.getUsuario().getEmail(), "SocioB", membresiaB.getFechaVencimiento());
    }

    @Test
    void membresiaQueVenceEnDiezDias_noRecibeAviso() {
        when(membresiaRepository.findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc(anyString(), any(LocalDate.class)))
                .thenReturn(List.of());

        scheduler.notificarMembresiasPorVencer();

        verify(membresiaRepository).findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc("Activa", HOY.plusDays(3));
        verifyNoInteractions(notificacionRepository, notificacionService);
    }
}
