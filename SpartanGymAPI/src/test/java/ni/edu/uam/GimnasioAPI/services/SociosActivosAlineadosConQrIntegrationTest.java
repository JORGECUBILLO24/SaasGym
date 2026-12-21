package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.controllers.OperacionController;
import ni.edu.uam.GimnasioAPI.integracion.IntegracionPostgresBase;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.util.EstadoAccesoSocio;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * "Socios activos" (reporte e inicio de recepción) tiene que contar a quien la entrada con QR
 * deja pasar hoy: membresía "Activa" que no venció, cuenta no desactivada y acceso no suspendido.
 * Cada caso se compara contra la decisión real de AsistenciaService.decidirAcceso.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class SociosActivosAlineadosConQrIntegrationTest extends IntegracionPostgresBase {

    @Autowired private ReporteService reporteService;
    @Autowired private AsistenciaService asistenciaService;
    @Autowired private OperacionController operacionController;
    @Autowired private SocioRepository socioRepository;
    @Autowired private ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository membresias;
    @Autowired private TransactionTemplate transaccion;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private NotificacionService notificacionService;

    private final List<UUID> usuarios = new ArrayList<>();
    private final Map<String, UUID> socios = new LinkedHashMap<>();
    private UUID gimnasioB;
    private UUID sucursalId;
    private UUID sucursalGimnasioB;
    private int tipoId;
    private int tipoGimnasioB;
    private String correoAdmin;
    private long activosAntesEnElGimnasio;

    @BeforeEach
    void preparar() {
        // El gimnasio de pruebas puede traer socios de otras pruebas: se mide la diferencia.
        activosAntesEnElGimnasio = reporteService.obtenerResumen(null).getMembresiasActivas();
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        gimnasioB = UUID.randomUUID();
        jdbc.update("INSERT INTO gimnasios (id, nombre_comercial, correo, slug) VALUES (?, ?, ?, ?)",
                gimnasioB, "Gym B " + sufijo, "b-" + sufijo + "@integracion.test", "gym-b-" + sufijo);
        sucursalId = crearSucursal(gimnasioPruebasId, "Sucursal IT socios activos " + sufijo);
        sucursalGimnasioB = crearSucursal(gimnasioB, "Sucursal B " + sufijo);
        tipoId = crearTipo(gimnasioPruebasId, "Plan IT activos " + sufijo);
        tipoGimnasioB = crearTipo(gimnasioB, "Plan IT B activos " + sufijo);

        LocalDate hoy = FechaNegocio.hoy();
        socios.put("vigente", crearSocio(gimnasioPruebasId, sucursalId, "vigente", true, "Activo"));
        socios.put("vence hoy", crearSocio(gimnasioPruebasId, sucursalId, "hoy", true, "Activo"));
        socios.put("vencido ayer", crearSocio(gimnasioPruebasId, sucursalId, "ayer", true, "Activo"));
        socios.put("suspendido", crearSocio(gimnasioPruebasId, sucursalId, "susp", true, "Suspendido"));
        socios.put("desactivado", crearSocio(gimnasioPruebasId, sucursalId, "desact", false, "Activo"));
        socios.put("programado", crearSocio(gimnasioPruebasId, sucursalId, "prog", true, "Inactivo"));
        UUID otroGimnasio = crearSocio(gimnasioB, sucursalGimnasioB, "gymb", true, "Activo");

        crearMembresia(gimnasioPruebasId, tipoId, socios.get("vigente"), "Activa", hoy.minusDays(5), hoy.plusDays(10));
        crearMembresia(gimnasioPruebasId, tipoId, socios.get("vence hoy"), "Activa", hoy.minusDays(30), hoy);
        // El vencimiento nocturno todavía no la cerró: sigue en estado Activa con la fecha pasada.
        crearMembresia(gimnasioPruebasId, tipoId, socios.get("vencido ayer"), "Activa", hoy.minusDays(31), hoy.minusDays(1));
        crearMembresia(gimnasioPruebasId, tipoId, socios.get("suspendido"), "Activa", hoy.minusDays(5), hoy.plusDays(10));
        crearMembresia(gimnasioPruebasId, tipoId, socios.get("desactivado"), "Activa", hoy.minusDays(5), hoy.plusDays(10));
        // Plan siguiente: arranca más adelante, hoy no abre la puerta.
        crearMembresia(gimnasioPruebasId, tipoId, socios.get("programado"), "Programada", hoy.plusDays(10), hoy.plusDays(40));
        crearMembresia(gimnasioB, tipoGimnasioB, otroGimnasio, "Activa", hoy.minusDays(5), hoy.plusDays(10));

        correoAdmin = "it-admin-" + sufijo + "@integracion.test";
        UUID admin = UUID.randomUUID();
        jdbc.update("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo) "
                        + "VALUES (?, ?, ?, 'hash', (SELECT id FROM roles WHERE nombre = 'ROLE_ADMIN'), TRUE)",
                admin, gimnasioPruebasId, correoAdmin);
        usuarios.add(admin);
        usuarios.add(otroGimnasio);
    }

    @AfterEach
    void limpiar() {
        List<UUID> todos = new ArrayList<>(socios.values());
        todos.addAll(usuarios);
        for (UUID id : todos) {
            jdbc.update("DELETE FROM membresias_socio WHERE socio_id = ?", id);
            jdbc.update("DELETE FROM pagos WHERE socio_id = ?", id);
        }
        for (UUID id : todos) {
            jdbc.update("DELETE FROM socios WHERE usuario_id = ?", id);
            jdbc.update("DELETE FROM usuarios WHERE id = ?", id);
        }
        jdbc.update("DELETE FROM sucursales WHERE id IN (?, ?)", sucursalId, sucursalGimnasioB);
        jdbc.update("DELETE FROM tipos_membresia WHERE id IN (?, ?)", tipoId, tipoGimnasioB);
        jdbc.update("DELETE FROM gimnasios WHERE id = ?", gimnasioB);
    }

    private boolean laEntradaConQrLoDejaPasar(UUID socioId) {
        return transaccion.execute(estado -> {
            Socio socio = socioRepository.findById(socioId).orElseThrow();
            return asistenciaService.decidirAcceso(socio).permitido();
        });
    }

    @Test
    void soloLosSociosQueElQrDejaPasarCuentanComoActivos() {
        Map<String, Boolean> pasan = new LinkedHashMap<>();
        socios.forEach((caso, id) -> pasan.put(caso, laEntradaConQrLoDejaPasar(id)));

        // Lo que decide el QR hoy (la fuente de verdad).
        assertThat(pasan).containsEntry("vigente", true).containsEntry("vence hoy", true)
                .containsEntry("vencido ayer", false).containsEntry("suspendido", false)
                .containsEntry("desactivado", false).containsEntry("programado", false);
        long esperados = pasan.values().stream().filter(Boolean::booleanValue).count();
        assertThat(esperados).isEqualTo(2);

        // Reporte: con y sin filtro de sucursal. El socio del otro gimnasio no cuenta.
        assertThat(reporteService.obtenerResumen(sucursalId.toString()).getMembresiasActivas()).isEqualTo(esperados);
        assertThat(reporteService.obtenerResumen(null).getMembresiasActivas())
                .isEqualTo(activosAntesEnElGimnasio + esperados);

        // Inicio de recepción: el mismo número, en las dos llaves que usa la web.
        var sesion = new UsernamePasswordAuthenticationToken(correoAdmin, null,
                List.of(new SimpleGrantedAuthority("ROLE_ADMIN")));
        SecurityContextHolder.getContext().setAuthentication(sesion);
        Map<String, Object> inicio;
        try {
            inicio = operacionController.inicioRecepcion(sesion).getBody();
        } finally {
            SecurityContextHolder.clearContext();
        }
        assertThat(((Number) inicio.get("sociosActivos")).longValue()).isEqualTo(activosAntesEnElGimnasio + esperados);
        assertThat(((Number) inicio.get("membresiasActivas")).longValue()).isEqualTo(activosAntesEnElGimnasio + esperados);
    }

    @Test
    void elPredicadoEnMemoriaCoincideConLaDecisionDelQr() {
        socios.forEach((caso, id) -> {
            boolean predicado = transaccion.execute(estado ->
                    EstadoAccesoSocio.puedeEntrar(membresiaDe(id)));
            assertThat(predicado).as(caso).isEqualTo(laEntradaConQrLoDejaPasar(id));
        });
    }

    private ni.edu.uam.GimnasioAPI.models.MembresiaSocio membresiaDe(UUID socioId) {
        return membresias.findBySocioUsuarioIdOrderByFechaInicioDesc(socioId).stream().findFirst().orElse(null);
    }

    private UUID crearSucursal(UUID gimnasio, String nombre) {
        return jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, ?, 'Managua', 50, '06:00', '22:00') RETURNING id", UUID.class, gimnasio, nombre);
    }

    private int crearTipo(UUID gimnasio, String nombre) {
        return jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, ?, 30, 25.00) RETURNING id", Integer.class, gimnasio, nombre);
    }

    private UUID crearSocio(UUID gimnasio, UUID sucursal, String alias, boolean cuentaActiva, String estadoAcceso) {
        UUID id = UUID.randomUUID();
        Integer rol = jdbc.queryForObject("SELECT id FROM roles WHERE nombre = 'ROLE_SOCIO'", Integer.class);
        jdbc.update("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo) VALUES (?, ?, ?, 'hash', ?, ?)",
                id, gimnasio, "it-act-" + alias + "-" + UUID.randomUUID().toString().substring(0, 8) + "@integracion.test",
                rol, cuentaActiva);
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, estado_acceso, sucursal_id) VALUES (?, ?, 'Socio', ?, ?, ?)",
                id, gimnasio, alias, estadoAcceso, sucursal);
        return id;
    }

    private void crearMembresia(UUID gimnasio, int tipo, UUID socio, String estado, LocalDate inicio, LocalDate vence) {
        UUID pago = jdbc.queryForObject("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago, estado) "
                + "VALUES (?, ?, ?, 'Efectivo', 'Confirmado') RETURNING id", UUID.class, gimnasio, socio, new BigDecimal("25.00"));
        jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)", gimnasio, socio, tipo, pago, inicio, vence, estado);
    }
}
