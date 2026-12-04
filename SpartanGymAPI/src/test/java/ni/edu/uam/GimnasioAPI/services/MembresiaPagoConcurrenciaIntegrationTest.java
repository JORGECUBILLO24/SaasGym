package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.PagoRequest;
import ni.edu.uam.GimnasioAPI.integracion.IntegracionPostgresBase;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.RolRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.TipoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Doble envío de un pago de membresía (doble clic, reintento de la app, dos pestañas) contra un
 * PostgreSQL real. Lo que se verifica es el DINERO: nunca debe quedar un pago cobrado sin la
 * membresía que le corresponde, ni dos membresías activas para el mismo socio.
 */
// La condicion va en cada clase: JUnit no la hereda de IntegracionPostgresBase.
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class MembresiaPagoConcurrenciaIntegrationTest extends IntegracionPostgresBase {

    private static final String EMAIL = "socio-it-membresia@ejemplo.com";

    @Autowired private MembresiaService membresiaService;
    @Autowired private PagoService pagoService;
    @Autowired private RolRepository rolRepository;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private SocioRepository socioRepository;
    @Autowired private TipoMembresiaRepository tipoMembresiaRepository;
    @Autowired private JdbcTemplate jdbc;

    private UUID socioId;
    private TipoMembresia tipo;
    /** Por qué falló cada hilo perdedor: si falla por otra cosa que la carrera, la prueba lo dice. */
    private final List<String> fallos = Collections.synchronizedList(new ArrayList<>());

    @BeforeEach
    void prepararSocio() {
        Rol rol = rolRepository.findByNombre("ROLE_SOCIO").orElseGet(() -> {
            Rol nuevo = new Rol();
            nuevo.setNombre("ROLE_SOCIO");
            return rolRepository.save(nuevo);
        });
        Usuario usuario = new Usuario();
        usuario.setEmail(EMAIL);
        usuario.setPasswordHash("$2a$10$hash-de-prueba");
        usuario.setRol(rol);
        usuario = usuarioRepository.save(usuario);

        Socio socio = new Socio();
        socio.setUsuario(usuario);
        socio.setNombres("Socio");
        socio.setApellidos("De Prueba");
        socio.setEstadoAcceso("Inactivo");
        socioRepository.save(socio);
        socioId = usuario.getId();

        TipoMembresia nuevoTipo = new TipoMembresia();
        nuevoTipo.setNombre("Plan IT " + UUID.randomUUID().toString().substring(0, 8));
        nuevoTipo.setDuracionDias(30);
        nuevoTipo.setPrecio(new BigDecimal("25.00"));
        tipo = tipoMembresiaRepository.save(nuevoTipo);
    }

    @AfterEach
    void limpiar() {
        jdbc.update("DELETE FROM membresias_socio WHERE socio_id = ?", socioId);
        jdbc.update("DELETE FROM pagos WHERE socio_id = ?", socioId);
        jdbc.update("DELETE FROM socios WHERE usuario_id = ?", socioId);
        jdbc.update("DELETE FROM usuarios WHERE id = ?", socioId);
        jdbc.update("DELETE FROM tipos_membresia WHERE id = ?", tipo.getId());
    }

    private int contar(String sql) {
        Integer total = jdbc.queryForObject(sql, Integer.class, socioId);
        return total == null ? 0 : total;
    }

    private int membresiasActivas() {
        return contar("SELECT COUNT(*) FROM membresias_socio WHERE socio_id = ? AND estado = 'Activa'");
    }

    private int pagos() {
        return contar("SELECT COUNT(*) FROM pagos WHERE socio_id = ?");
    }

    private int ejecutarEnParalelo(int hilos, Callable<Void> tarea) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        CountDownLatch listos = new CountDownLatch(hilos);
        CountDownLatch salida = new CountDownLatch(1);
        AtomicInteger exitos = new AtomicInteger();
        List<Future<?>> futuros = new ArrayList<>();
        for (int i = 0; i < hilos; i++) {
            futuros.add(pool.submit(() -> {
                try {
                    TenantContext.setTenant(gimnasioPruebasId);
                    listos.countDown();
                    salida.await();
                    try {
                        tarea.call();
                        exitos.incrementAndGet();
                    } catch (Exception perdedor) {
                        // Los perdedores de la carrera fallan (Conflicto / integridad): es lo correcto.
                        // Se guarda la causa para comprobar que no fallaron por otra razón.
                        Throwable raiz = perdedor;
                        while (raiz.getCause() != null) raiz = raiz.getCause();
                        fallos.add(perdedor.getClass().getSimpleName() + ": " + raiz.getMessage());
                    }
                    return null;
                } finally {
                    TenantContext.clear();
                }
            }));
        }
        listos.await(10, TimeUnit.SECONDS);
        salida.countDown();
        for (Future<?> futuro : futuros) {
            futuro.get(60, TimeUnit.SECONDS);
        }
        pool.shutdown();
        return exitos.get();
    }

    @Test
    void renovarVariasVecesALaVez_noDejaDosMembresiasActivasNiPagosHuerfanos() throws Exception {
        // Parte de un socio con membresía activa; cada renovación la cobra recepción en mostrador.
        pagoService.registrarPagoYMembresia(cobroEnRecepcion());
        assertThat(membresiasActivas()).isEqualTo(1);
        assertThat(pagos()).isEqualTo(1);

        int exitos = ejecutarEnParalelo(6, () -> {
            pagoService.registrarPagoYMembresia(cobroEnRecepcion());
            return null;
        });

        // Cuántas terminan depende del orden real de los hilos: si una renovación acaba antes de
        // que empiece otra, la segunda es una renovación válida más. Lo que nunca puede pasar es
        // quedar con dos membresías activas o con un pago que no tenga su membresía.
        // Cada perdedor tiene que haber chocado con la regla de «una sola membresía activa». Si falla
        // por otra cosa (sin gimnasio en el hilo, sin conexión...), la prueba lo muestra en vez de
        // reportar solo «0 renovaciones».
        assertThat(fallos).as("causa de las renovaciones que fallaron")
                .allSatisfy(fallo -> assertThat(fallo).contains("idx_membresia_activa_unica"));
        assertThat(exitos).as("renovaciones simultáneas que terminaron bien; fallos: %s", fallos).isBetween(1, 6);
        assertThat(membresiasActivas()).as("membresías activas").isEqualTo(1);
        assertThat(pagos()).as("pagos: el inicial + uno por cada renovación que terminó").isEqualTo(1 + exitos);
        assertThat(contar("SELECT COUNT(*) FROM membresias_socio WHERE socio_id = ?"))
                .as("membresías totales: una por pago (las anteriores quedan 'Renovada')").isEqualTo(1 + exitos);
    }

    private PagoRequest cobroEnRecepcion() {
        PagoRequest request = new PagoRequest();
        request.setIdSocio(socioId);
        request.setIdTipoMembresia(tipo.getId());
        request.setMetodoPago("Efectivo");
        return request;
    }
}
