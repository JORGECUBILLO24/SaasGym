package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.controllers.OperacionController;
import ni.edu.uam.GimnasioAPI.dto.DashboardResponse;
import ni.edu.uam.GimnasioAPI.dto.MarcarEjercicioRequest;
import ni.edu.uam.GimnasioAPI.dto.RutinaDetalleRequest;
import ni.edu.uam.GimnasioAPI.dto.RutinaRequest;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.integracion.IntegracionPostgresBase;
import ni.edu.uam.GimnasioAPI.repositories.EjercicioCompletadoRepository;
import ni.edu.uam.GimnasioAPI.repositories.RutinaRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Editar una rutina rehace sus filas de detalle_rutinas. Los "completados" del socio
 * no pueden depender de esas filas: se perdería el avance de la semana y el historial.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class CompletadosAlEditarRutinaIntegrationTest extends IntegracionPostgresBase {

    @Autowired private RutinaService rutinaService;
    @Autowired private EjercicioCompletadoService completadoService;
    @Autowired private DashboardService dashboardService;
    @Autowired private OperacionController operacionController;
    @Autowired private RutinaRepository rutinas;
    @Autowired private EjercicioCompletadoRepository completados;
    @Autowired private JdbcTemplate jdbc;
    @MockitoBean private NotificacionService notificacionService;

    private UUID sucursalId;
    private UUID entrenadorId;
    private UUID socioId;
    private String correoEntrenador;
    private String correoSocio;
    private List<Long> ejercicios;

    @BeforeEach
    void preparar() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        sucursalId = jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, ?, 'Managua', 50, '06:00', '22:00') RETURNING id", UUID.class,
                gimnasioPruebasId, "Sucursal IT completados " + sufijo);
        correoEntrenador = "it-comp-ent-" + sufijo + "@integracion.test";
        entrenadorId = crearUsuario(correoEntrenador, "ROLE_ENTRENADOR");
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Coach', 'IT', ?)",
                entrenadorId, gimnasioPruebasId, sucursalId);
        correoSocio = "it-comp-socio-" + sufijo + "@integracion.test";
        socioId = crearUsuario(correoSocio, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, estado_acceso, sucursal_id) "
                + "VALUES (?, ?, 'Socio', 'IT', 'Activo', ?)", socioId, gimnasioPruebasId, sucursalId);
        ejercicios = jdbc.queryForList("SELECT id FROM ejercicios ORDER BY id LIMIT 3", Long.class);
    }

    @AfterEach
    void limpiar() {
        jdbc.update("DELETE FROM rutinas WHERE socio_id = ?", socioId);
        jdbc.update("DELETE FROM socios WHERE usuario_id = ?", socioId);
        jdbc.update("DELETE FROM personal WHERE usuario_id = ?", entrenadorId);
        jdbc.update("DELETE FROM usuarios WHERE id IN (?, ?)", socioId, entrenadorId);
        jdbc.update("DELETE FROM sucursales WHERE id = ?", sucursalId);
    }

    private UUID crearUsuario(String correo, String rol) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo) "
                + "VALUES (?, ?, ?, 'hash', (SELECT id FROM roles WHERE nombre = ?), TRUE)",
                id, gimnasioPruebasId, correo, rol);
        return id;
    }

    private RutinaRequest solicitud(Long... ids) {
        RutinaRequest request = new RutinaRequest();
        request.setIdSocio(socioId);
        request.setIdEntrenador(entrenadorId);
        request.setNombre("Rutina IT");
        request.setDetalles(Arrays.stream(ids).map(id -> {
            RutinaDetalleRequest detalle = new RutinaDetalleRequest();
            detalle.setIdEjercicio(id);
            detalle.setSeries(3);
            detalle.setRepeticiones(12);
            return detalle;
        }).toList());
        return request;
    }

    private UUID crearRutina(Long... ids) {
        return rutinaService.crearRutinaPersonalizada(solicitud(ids)).getId();
    }

    private Authentication entrenador() {
        return new UsernamePasswordAuthenticationToken(correoEntrenador, null,
                List.of(new SimpleGrantedAuthority("ROLE_ENTRENADOR")));
    }

    private void marcar(UUID rutinaId, Long ejercicioId, LocalDate fecha, boolean completado) {
        MarcarEjercicioRequest request = new MarcarEjercicioRequest();
        request.setCompletado(completado);
        request.setFecha(fecha);
        completadoService.marcarCompletado(correoSocio, rutinaId, ejercicioId, request);
    }

    /** Lo que hay de verdad en la base, como "ejercicio@fecha". */
    private List<String> historial(UUID rutinaId) {
        return jdbc.queryForList("SELECT ejercicio_id || '@' || fecha FROM ejercicios_completados "
                + "WHERE rutina_id = ? ORDER BY ejercicio_id, fecha", String.class, rutinaId);
    }

    @Test
    void editarLaRutinaConservaLosCompletadosDeHoyYDeDiasAnteriores() {
        Long press = ejercicios.get(0), remo = ejercicios.get(1);
        UUID rutinaId = crearRutina(press, remo);
        LocalDate hoy = FechaNegocio.hoy();
        for (LocalDate fecha : List.of(hoy, hoy.minusDays(1), hoy.minusDays(14))) {
            marcar(rutinaId, press, fecha, true);
            marcar(rutinaId, remo, fecha, true);
        }
        List<String> antes = historial(rutinaId);
        assertThat(antes).hasSize(6);

        rutinaService.actualizarRutina(rutinaId, solicitud(press, remo), entrenador());

        assertThat(historial(rutinaId)).isEqualTo(antes);
    }

    @Test
    void cambiarSeriesYRepeticionesNoTocaElHistorialNiElAvance() {
        Long press = ejercicios.get(0), remo = ejercicios.get(1);
        UUID rutinaId = crearRutina(press, remo);
        marcar(rutinaId, press, FechaNegocio.hoy(), true);
        List<String> antes = historial(rutinaId);

        RutinaRequest cambios = solicitud(press, remo);
        cambios.getDetalles().get(0).setSeries(5);
        cambios.getDetalles().get(0).setRepeticiones(5);
        Map<String, Object> respuesta = rutinaService.actualizarRutina(rutinaId, cambios, entrenador());

        assertThat(historial(rutinaId)).isEqualTo(antes);
        assertThat(ejercicio(respuesta, press)).containsEntry("series", 5).containsEntry("repeticiones", 5)
                .containsEntry("completadoEstaSemana", true);
        assertAvance(respuesta, 1, 2);
    }

    @Test
    void quitarUnEjercicioConservaSuHistorialPeroYaNoSaleNiCuenta() {
        Long press = ejercicios.get(0), remo = ejercicios.get(1);
        UUID rutinaId = crearRutina(press, remo);
        LocalDate hoy = FechaNegocio.hoy();
        marcar(rutinaId, press, hoy, true);
        marcar(rutinaId, remo, hoy, true);
        marcar(rutinaId, remo, hoy.minusDays(14), true);
        List<String> antes = historial(rutinaId);

        Map<String, Object> respuesta = rutinaService.actualizarRutina(rutinaId, solicitud(press), entrenador());

        assertThat(historial(rutinaId)).isEqualTo(antes);
        assertThat(idsDeEjercicios(respuesta)).containsExactly(press);
        // Sin filtrar por la rutina vigente serían 2 de 1 (200 %).
        assertAvance(respuesta, 1, 1);
        assertAvanceDelSocio(1, 1);
    }

    @Test
    void elAvanceNoCuentaLoQueSeHizoEnUnEjercicioQuitado() {
        Long press = ejercicios.get(0), remo = ejercicios.get(1);
        UUID rutinaId = crearRutina(press, remo);
        marcar(rutinaId, remo, FechaNegocio.hoy(), true);

        Map<String, Object> respuesta = rutinaService.actualizarRutina(rutinaId, solicitud(press), entrenador());

        assertAvance(respuesta, 0, 1);
        assertAvanceDelSocio(0, 1);
        assertThat(historial(rutinaId)).hasSize(1);
    }

    @Test
    void volverAAgregarUnEjercicioRecuperaSuHistorial() {
        Long press = ejercicios.get(0), remo = ejercicios.get(1);
        UUID rutinaId = crearRutina(press, remo);
        marcar(rutinaId, remo, FechaNegocio.hoy(), true);
        List<String> antes = historial(rutinaId);
        rutinaService.actualizarRutina(rutinaId, solicitud(press), entrenador());

        Map<String, Object> respuesta = rutinaService.actualizarRutina(rutinaId, solicitud(press, remo), entrenador());

        assertThat(historial(rutinaId)).isEqualTo(antes);
        assertThat(ejercicio(respuesta, remo)).containsEntry("completadoEstaSemana", true);
        assertAvance(respuesta, 1, 2);
    }

    @Test
    void unEjercicioNuevoEmpiezaSinCompletar() {
        Long press = ejercicios.get(0), remo = ejercicios.get(1), sentadilla = ejercicios.get(2);
        UUID rutinaId = crearRutina(press, remo);
        marcar(rutinaId, press, FechaNegocio.hoy(), true);
        marcar(rutinaId, remo, FechaNegocio.hoy(), true);

        Map<String, Object> respuesta = rutinaService.actualizarRutina(rutinaId,
                solicitud(press, remo, sentadilla), entrenador());

        assertThat(ejercicio(respuesta, sentadilla)).containsEntry("completadoEstaSemana", false);
        assertAvance(respuesta, 2, 3);
        assertAvanceDelSocio(2, 3);
    }

    @Test
    void marcarYDesmarcarSoloValeConLosEjerciciosQueHoyEstanEnLaRutina() {
        Long press = ejercicios.get(0), remo = ejercicios.get(1);
        UUID rutinaId = crearRutina(press, remo);
        LocalDate hoy = FechaNegocio.hoy();
        marcar(rutinaId, remo, hoy, true);
        rutinaService.actualizarRutina(rutinaId, solicitud(press), entrenador());
        List<String> quitado = historial(rutinaId);

        assertThatThrownBy(() -> marcar(rutinaId, remo, hoy.minusDays(1), true))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> marcar(rutinaId, remo, hoy, false))
                .isInstanceOf(ReglaNegocioException.class);
        assertThat(historial(rutinaId)).isEqualTo(quitado);

        marcar(rutinaId, press, hoy, true);
        marcar(rutinaId, press, hoy, true);
        assertThat(historial(rutinaId)).containsExactly(press + "@" + hoy, remo + "@" + hoy);
        marcar(rutinaId, press, hoy, false);
        assertThat(historial(rutinaId)).isEqualTo(quitado);
    }

    @Test
    void borrarLaRutinaBorraSusCompletadosTambienLosDeEjerciciosQuitados() {
        Long press = ejercicios.get(0), remo = ejercicios.get(1);
        UUID rutinaId = crearRutina(press, remo);
        marcar(rutinaId, press, FechaNegocio.hoy(), true);
        marcar(rutinaId, remo, FechaNegocio.hoy(), true);
        rutinaService.actualizarRutina(rutinaId, solicitud(press), entrenador());

        rutinas.deleteById(rutinaId);

        assertThat(historial(rutinaId)).isEmpty();
    }

    @Test
    void borrarAlSocioNoDejaCompletadosHuerfanos() {
        Long press = ejercicios.get(0), remo = ejercicios.get(1);
        UUID rutinaId = crearRutina(press, remo);
        marcar(rutinaId, press, FechaNegocio.hoy(), true);
        marcar(rutinaId, remo, FechaNegocio.hoy(), true);
        rutinaService.actualizarRutina(rutinaId, solicitud(press), entrenador());

        jdbc.update("DELETE FROM socios WHERE usuario_id = ?", socioId);

        assertThat(historial(rutinaId)).isEmpty();
    }

    @Test
    void otroGimnasioNoVeNiCambiaElHistorial() {
        Long press = ejercicios.get(0), remo = ejercicios.get(1);
        UUID rutinaId = crearRutina(press, remo);
        LocalDate hoy = FechaNegocio.hoy();
        marcar(rutinaId, press, hoy, true);
        marcar(rutinaId, remo, hoy, true);
        rutinaService.actualizarRutina(rutinaId, solicitud(press), entrenador());
        List<String> antes = historial(rutinaId);

        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        UUID gimnasioB = UUID.randomUUID();
        jdbc.update("INSERT INTO gimnasios (id, nombre_comercial, correo, slug) VALUES (?, ?, ?, ?)",
                gimnasioB, "Gym B " + sufijo, "b-" + sufijo + "@integracion.test", "gym-b-" + sufijo);
        String correoB = "it-comp-b-" + sufijo + "@integracion.test";
        UUID socioB = UUID.randomUUID();
        try {
            jdbc.update("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo) "
                    + "VALUES (?, ?, ?, 'hash', (SELECT id FROM roles WHERE nombre = 'ROLE_SOCIO'), TRUE)",
                    socioB, gimnasioB, correoB);
            jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, estado_acceso) "
                    + "VALUES (?, ?, 'Socio', 'B', 'Activo')", socioB, gimnasioB);
            TenantContext.setTenant(gimnasioB);

            assertThat(completados.findByRutinaIdAndFechaBetween(rutinaId, hoy, hoy)).isEmpty();
            MarcarEjercicioRequest desmarcar = new MarcarEjercicioRequest();
            desmarcar.setCompletado(false);
            assertThatThrownBy(() -> completadoService.marcarCompletado(correoB, rutinaId, press, desmarcar))
                    .isInstanceOf(RecursoNoEncontradoException.class);
            assertThatThrownBy(() -> rutinaService.actualizarRutina(rutinaId, solicitud(press), entrenador()))
                    .isInstanceOf(RecursoNoEncontradoException.class);
        } finally {
            TenantContext.setTenant(gimnasioPruebasId);
            jdbc.update("DELETE FROM socios WHERE usuario_id = ?", socioB);
            jdbc.update("DELETE FROM usuarios WHERE id = ?", socioB);
            jdbc.update("DELETE FROM gimnasios WHERE id = ?", gimnasioB);
        }

        assertThat(historial(rutinaId)).isEqualTo(antes);
        assertThat(jdbc.queryForList("SELECT DISTINCT gimnasio_id FROM ejercicios_completados WHERE rutina_id = ?",
                UUID.class, rutinaId)).containsExactly(gimnasioPruebasId);
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> ejerciciosDe(Map<String, Object> rutina) {
        return (List<Map<String, Object>>) rutina.get("ejercicios");
    }

    private List<Long> idsDeEjercicios(Map<String, Object> rutina) {
        return ejerciciosDe(rutina).stream().map(e -> (Long) e.get("ejercicioId")).toList();
    }

    private Map<String, Object> ejercicio(Map<String, Object> rutina, Long id) {
        return ejerciciosDe(rutina).stream().filter(e -> id.equals(e.get("ejercicioId"))).findFirst().orElseThrow();
    }

    private void assertAvance(Map<String, Object> rutina, int completadosSemana, int planificados) {
        assertThat(rutina)
                .containsEntry("completadosSemana", completadosSemana)
                .containsEntry("planificadosSemana", planificados)
                .containsEntry("progresoSemana", (double) completadosSemana / planificados);
    }

    /** Lo que ve el socio: su inicio y su lista de rutinas. */
    private void assertAvanceDelSocio(int completadosSemana, int planificados) {
        DashboardResponse inicio = dashboardService.obtenerDashboardInicio(socioId);
        assertThat(inicio.getCompletadosSemana()).isEqualTo(completadosSemana);
        assertThat(inicio.getPlanificadosSemana()).isEqualTo(planificados);
        assertThat(inicio.getProgresoSemana()).isEqualTo((double) completadosSemana / planificados);

        var sesion = new UsernamePasswordAuthenticationToken(correoSocio, null,
                List.of(new SimpleGrantedAuthority("ROLE_SOCIO")));
        SecurityContextHolder.getContext().setAuthentication(sesion);
        try {
            assertAvance(operacionController.rutinasSocio(socioId, sesion).getBody().get(0),
                    completadosSemana, planificados);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
