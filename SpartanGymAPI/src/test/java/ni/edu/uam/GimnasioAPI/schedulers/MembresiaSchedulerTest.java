package ni.edu.uam.GimnasioAPI.schedulers;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Notificacion;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.services.TenantLookupService;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MembresiaSchedulerTest {

    @Mock private MembresiaSocioRepository membresiaRepository;
    @Mock private NotificacionRepository notificacionRepository;
    @Mock private SocioRepository socioRepository;
    @Mock private NotificacionService notificacionService;
    @Mock private TenantLookupService tenantLookupService;
    @Mock private PlatformTransactionManager transactionManager;

    @InjectMocks
    private MembresiaScheduler scheduler;
    private final UUID gimnasioId = UUID.randomUUID();

    @org.junit.jupiter.api.BeforeEach
    void prepararTenant() {
        when(tenantLookupService.listarGimnasiosActivos()).thenReturn(List.of(gimnasioId));
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
    }

    @org.junit.jupiter.api.AfterEach
    void limpiarTenant() {
        TenantContext.clear();
    }

    private MembresiaSocio membresiaCon(Socio socio) {
        MembresiaSocio membresia = new MembresiaSocio();
        membresia.setId(UUID.randomUUID());
        membresia.setSocio(socio);
        membresia.setEstado("Activa");
        return membresia;
    }

    private MembresiaSocio membresiaCon(Socio socio, LocalDate fechaVencimiento) {
        MembresiaSocio membresia = membresiaCon(socio);
        membresia.setFechaVencimiento(fechaVencimiento);
        return membresia;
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

    @Test
    void unSocioQueFalla_noImpideQueSeProcesenLosDemas() {
        Socio socioRoto = socioValido("Roto");
        Socio socioSano1 = socioValido("Sano1");
        Socio socioSano2 = socioValido("Sano2");

        MembresiaSocio membresiaRota = membresiaCon(socioRoto);
        MembresiaSocio membresiaSana1 = membresiaCon(socioSano1);
        MembresiaSocio membresiaSana2 = membresiaCon(socioSano2);

        when(membresiaRepository.findByEstadoAndFechaVencimientoBefore(eq("Activa"), any(LocalDate.class)))
                .thenReturn(List.of(membresiaRota, membresiaSana1, membresiaSana2));

        // El socio "roto" simula un dato corrupto: falla justo al guardar su membresía.
        when(membresiaRepository.save(membresiaRota)).thenThrow(new RuntimeException("fila corrupta"));

        scheduler.verificarMembresiasVencidas();

        // Los dos socios sanos, que venian DESPUES del roto en la lista, se procesaron igual.
        verify(membresiaRepository).save(membresiaSana1);
        verify(membresiaRepository).save(membresiaSana2);
        verify(socioRepository).save(socioSano1);
        verify(socioRepository).save(socioSano2);
        verify(notificacionService).enviarCorreoVencimiento(gimnasioId, socioSano1.getUsuario().getEmail(), "Sano1");
        verify(notificacionService).enviarCorreoVencimiento(gimnasioId, socioSano2.getUsuario().getEmail(), "Sano2");

        // El socio roto nunca llego a bloquearsele el acceso, porque el guardado de su
        // membresia fallo antes de esa linea.
        verify(socioRepository, never()).save(socioRoto);
    }

    @Test
    void todosLosSociosSanos_seProcesanNormalmente() {
        Socio socio = socioValido("Ana");
        MembresiaSocio membresia = membresiaCon(socio);

        when(membresiaRepository.findByEstadoAndFechaVencimientoBefore(eq("Activa"), any(LocalDate.class)))
                .thenReturn(List.of(membresia));

        scheduler.verificarMembresiasVencidas();

        assertEquals("Vencida", membresia.getEstado());
        assertEquals("Inactivo", socio.getEstadoAcceso());
        verify(notificacionService).enviarCorreoVencimiento(gimnasioId, socio.getUsuario().getEmail(), "Ana");
    }

    @Test
    void membresiaQueVenceEnTresDias_recibeAvisoPersonalYCorreo() {
        LocalDate fechaVencimiento = LocalDate.now().plusDays(3);
        Socio socio = socioValido("Ana");
        MembresiaSocio membresia = membresiaCon(socio, fechaVencimiento);
        String mensaje = mensajeAviso(fechaVencimiento);

        when(membresiaRepository.findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc(
                "Activa", fechaVencimiento
        )).thenReturn(List.of(membresia));

        scheduler.notificarMembresiasPorVencer();

        verify(notificacionRepository).existsByUsuarioIdAndTipoAndMensaje(
                socio.getUsuario().getId(), "VENCIMIENTO", mensaje
        );
        verify(notificacionService).registrarNotificacion(
                socio.getUsuario(), "VENCIMIENTO", "Membresía próxima a vencer", mensaje
        );
        verify(notificacionService).enviarCorreoProximoVencimiento(
                gimnasioId, socio.getUsuario().getEmail(), "Ana", fechaVencimiento
        );
    }

    @Test
    void avisoDeVencimiento_mencionaElPlanSiguienteElegido() {
        LocalDate fechaVencimiento = LocalDate.now().plusDays(3);
        Socio socio = socioValido("Ana");
        TipoMembresia plan = new TipoMembresia();
        plan.setNombre("Plan Plus");
        socio.setTipoMembresiaSiguiente(plan);
        MembresiaSocio membresia = membresiaCon(socio, fechaVencimiento);
        String mensaje = "Tu membresía vence el "
                + fechaVencimiento.format(DateTimeFormatter.ofPattern("dd/MM"))
                + ". El plan elegido para el próximo período es Plan Plus. Renuévala en recepción";
        when(membresiaRepository.findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc(
                "Activa", fechaVencimiento
        )).thenReturn(List.of(membresia));

        scheduler.notificarMembresiasPorVencer();

        verify(notificacionService).registrarNotificacion(
                socio.getUsuario(), "VENCIMIENTO", "Membresía próxima a vencer", mensaje
        );
    }

    @Test
    void vencimientoActivaElPlanProgramado_sinInterrumpirElAcceso() {
        Socio socio = socioValido("Ana");
        socio.setEstadoAcceso("Activo");
        MembresiaSocio actual = membresiaCon(socio, LocalDate.now().minusDays(1));
        MembresiaSocio programada = membresiaCon(socio, LocalDate.now().plusDays(30));
        programada.setFechaInicio(LocalDate.now());
        programada.setEstado("Programada");
        when(membresiaRepository.findByEstadoAndFechaVencimientoBefore(
                "Activa", LocalDate.now()
        )).thenReturn(List.of(actual));
        when(membresiaRepository.findFirstBySocioUsuarioIdAndEstadoAndFechaInicioLessThanEqual(
                socio.getUsuarioId(), "Programada", LocalDate.now()
        )).thenReturn(java.util.Optional.of(programada));

        scheduler.verificarMembresiasVencidas();

        assertEquals("Vencida", actual.getEstado());
        assertEquals("Activa", programada.getEstado());
        assertEquals("Activo", socio.getEstadoAcceso());
        verify(notificacionService, never()).enviarCorreoVencimiento(any(), any(), any());
    }

    @Test
    void membresiaQueVenceEnDiezDias_noRecibeAviso() {
        LocalDate fechaRecordatorio = LocalDate.now().plusDays(3);
        Socio socio = socioValido("Ana");
        MembresiaSocio membresia = membresiaCon(socio, LocalDate.now().plusDays(10));

        when(membresiaRepository.findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc(
                anyString(), any(LocalDate.class)
        )).thenAnswer(invocation -> invocation.<LocalDate>getArgument(1).equals(membresia.getFechaVencimiento())
                ? List.of(membresia)
                : List.of());

        scheduler.notificarMembresiasPorVencer();

        verify(membresiaRepository).findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc(
                "Activa", fechaRecordatorio
        );
        verifyNoInteractions(notificacionRepository, notificacionService);
    }

    @Test
    void alEjecutarseDosVeces_creaUnSoloAvisoYEnviaUnCorreo() {
        LocalDate fechaVencimiento = LocalDate.now().plusDays(3);
        Socio socio = socioValido("Ana");
        MembresiaSocio membresia = membresiaCon(socio, fechaVencimiento);
        String mensaje = mensajeAviso(fechaVencimiento);
        AtomicBoolean avisoPersistido = new AtomicBoolean();

        when(membresiaRepository.findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc(
                "Activa", fechaVencimiento
        )).thenReturn(List.of(membresia));
        when(notificacionRepository.existsByUsuarioIdAndTipoAndMensaje(
                socio.getUsuario().getId(), "VENCIMIENTO", mensaje
        )).thenAnswer(invocation -> avisoPersistido.get());
        doAnswer(invocation -> {
            avisoPersistido.set(true);
            return new Notificacion();
        }).when(notificacionService).registrarNotificacion(
                any(), anyString(), anyString(), anyString()
        );

        scheduler.notificarMembresiasPorVencer();
        scheduler.notificarMembresiasPorVencer();

        verify(notificacionService, times(1)).registrarNotificacion(
                socio.getUsuario(), "VENCIMIENTO", "Membresía próxima a vencer", mensaje
        );
        verify(notificacionService, times(1)).enviarCorreoProximoVencimiento(
                gimnasioId, socio.getUsuario().getEmail(), "Ana", fechaVencimiento
        );
    }

    @Test
    void cadaGimnasioNotificaSoloBajoSuTenant() {
        UUID otroGimnasioId = UUID.randomUUID();
        Socio socioA = socioValido("SocioA");
        Socio socioB = socioValido("SocioB");
        MembresiaSocio membresiaA = membresiaCon(socioA, LocalDate.now().plusDays(3));
        MembresiaSocio membresiaB = membresiaCon(socioB, LocalDate.now().plusDays(3));
        List<UUID> gimnasiosAlRegistrar = new ArrayList<>();

        when(tenantLookupService.listarGimnasiosActivos()).thenReturn(List.of(gimnasioId, otroGimnasioId));
        when(membresiaRepository.findByEstadoAndFechaVencimientoOrderByFechaVencimientoAsc(
                eq("Activa"), eq(LocalDate.now().plusDays(3))
        )).thenAnswer(invocation -> TenantContext.requireTenantId().equals(gimnasioId)
                ? List.of(membresiaA)
                : List.of(membresiaB));
        doAnswer(invocation -> {
            gimnasiosAlRegistrar.add(TenantContext.requireTenantId());
            return new Notificacion();
        }).when(notificacionService).registrarNotificacion(any(), anyString(), anyString(), anyString());

        scheduler.notificarMembresiasPorVencer();

        assertEquals(List.of(gimnasioId, otroGimnasioId), gimnasiosAlRegistrar);
        verify(notificacionService).enviarCorreoProximoVencimiento(
                gimnasioId, socioA.getUsuario().getEmail(), "SocioA", membresiaA.getFechaVencimiento()
        );
        verify(notificacionService).enviarCorreoProximoVencimiento(
                otroGimnasioId, socioB.getUsuario().getEmail(), "SocioB", membresiaB.getFechaVencimiento()
        );
    }

    private String mensajeAviso(LocalDate fechaVencimiento) {
        return "Tu membresía vence el " + fechaVencimiento.format(DateTimeFormatter.ofPattern("dd/MM"))
                + ". Renuévala en recepción";
    }
}
