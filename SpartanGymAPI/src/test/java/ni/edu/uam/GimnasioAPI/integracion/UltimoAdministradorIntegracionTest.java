package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/** Un gimnasio sin ningún administrador activo queda cerrado para su dueño: no se puede llegar a eso. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class UltimoAdministradorIntegracionTest extends IntegracionPostgresBase {

    private record CuentaAdmin(UUID id, String correo, String token) {}

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtService jwtService;
    @Autowired private WebApplicationContext applicationContext;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private ni.edu.uam.GimnasioAPI.services.NotificacionService notificacionService;

    private MockMvc mockMvc;
    private UUID gimnasio;
    private CuentaAdmin admin;

    @BeforeEach
    void gimnasioConUnSoloAdmin() {
        mockMvc = webAppContextSetup(applicationContext).apply(springSecurity()).build();
        gimnasio = nuevoGimnasio();
        admin = cuenta(gimnasio, "ROLE_ADMIN", true);
    }

    @Test
    void desactivarAlUltimoAdminSeRechaza() throws Exception {
        assertThat(desactivar(admin, admin)).isEqualTo(409);

        assertThat(activo(admin)).isTrue();
    }

    @Test
    void degradarAlUltimoAdminSeRechaza() throws Exception {
        assertThat(cambiarRol(admin, admin, "RECEPCIONISTA")).isEqualTo(409);

        assertThat(rol(admin)).isEqualTo("ROLE_ADMIN");
    }

    @Test
    void dejarloComoAdminNoEsDegradarlo() throws Exception {
        assertThat(cambiarRol(admin, admin, "ADMIN")).isEqualTo(200);
    }

    @Test
    void siHayOtroAdminActivoSePuedeDegradarYDesactivar() throws Exception {
        CuentaAdmin segundo = cuenta(gimnasio, "ROLE_ADMIN", true);
        CuentaAdmin tercero = cuenta(gimnasio, "ROLE_ADMIN", true);

        conSucursal(segundo);
        assertThat(cambiarRol(admin, segundo, "RECEPCIONISTA")).isEqualTo(200);
        assertThat(desactivar(admin, tercero)).isEqualTo(200);

        assertThat(rol(segundo)).isEqualTo("ROLE_RECEPCIONISTA");
        assertThat(activo(tercero)).isFalse();
    }

    @Test
    void niUnAdminInactivoNiElDeOtroGimnasioCuentan() throws Exception {
        cuenta(gimnasio, "ROLE_ADMIN", false);
        cuenta(nuevoGimnasio(), "ROLE_ADMIN", true);

        assertThat(desactivar(admin, admin)).isEqualTo(409);
        // Un superadmin que todavía no pasó a administrador tampoco puede dejar el gimnasio sin ninguno.
        assertThat(desactivar(cuenta(gimnasio, "ROLE_SUPERADMIN", true), admin)).isEqualTo(409);
    }

    @Test
    void quitarARecepcionNoDependeDeCuantosAdminsHay() throws Exception {
        CuentaAdmin recepcion = cuenta(gimnasio, "ROLE_RECEPCIONISTA", true);

        assertThat(desactivar(admin, recepcion)).isEqualTo(200);
    }

    @Test
    void siDosAdminsSeDesactivanALaVezQuedaUno() throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(2);
        try {
            for (int ronda = 0; ronda < 5; ronda++) {
                UUID otro = nuevoGimnasio();
                CuentaAdmin a = cuenta(otro, "ROLE_ADMIN", true);
                CuentaAdmin b = cuenta(otro, "ROLE_ADMIN", true);
                CountDownLatch salida = new CountDownLatch(1);
                Future<Integer> aQuitaB = hilos.submit(() -> { salida.await(); return desactivar(a, b); });
                Future<Integer> bQuitaA = hilos.submit(() -> { salida.await(); return desactivar(b, a); });
                salida.countDown();

                List<Integer> estados = List.of(aQuitaB.get(20, TimeUnit.SECONDS), bQuitaA.get(20, TimeUnit.SECONDS));

                // La segunda recibe 409, o 401 si su propia cuenta ya estaba desactivada al llegar.
                assertThat(estados).containsOnlyOnce(200);
                assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM usuarios WHERE gimnasio_id = ? AND activo", Integer.class, otro)).isEqualTo(1);
            }
        } finally {
            hilos.shutdownNow();
        }
    }

    @Test
    void elAdminCreaOtroAdminEnSuGimnasioPeroNoUnSuperadmin() throws Exception {
        String correo = "nuevo-" + UUID.randomUUID() + "@integracion.test";

        assertThat(registrar("ADMIN", correo)).isEqualTo(200);
        assertThat(registrar("SUPERADMIN", "super-" + correo)).isEqualTo(400);

        assertThat(jdbcTemplate.queryForObject("""
                SELECT r.nombre FROM usuarios u JOIN roles r ON r.id = u.rol_id
                WHERE u.gimnasio_id = ? AND u.email = ?
                """, String.class, gimnasio, correo)).isEqualTo("ROLE_ADMIN");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM usuarios WHERE email = ?", Integer.class, "super-" + correo)).isZero();
    }

    private void conSucursal(CuentaAdmin cuenta) {
        UUID sucursal = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO sucursales (id, gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre)
                VALUES (?, ?, 'Central', 'Managua', 50, '06:00', '22:00')
                """, sucursal, gimnasio);
        jdbcTemplate.update("UPDATE personal SET sucursal_id = ? WHERE usuario_id = ?", sucursal, cuenta.id());
    }

    private int desactivar(CuentaAdmin actor, CuentaAdmin objetivo) throws Exception {
        return mockMvc.perform(delete("/api/personal/{id}", objetivo.id()).header("Authorization", actor.token()))
                .andReturn().getResponse().getStatus();
    }

    private int cambiarRol(CuentaAdmin actor, CuentaAdmin objetivo, String rol) throws Exception {
        return mockMvc.perform(patch("/api/personal/{id}/rol", objetivo.id()).header("Authorization", actor.token())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rol\":\"" + rol + "\"}"))
                .andReturn().getResponse().getStatus();
    }

    private int registrar(String rol, String correo) throws Exception {
        return mockMvc.perform(post("/api/personal/registrar").header("Authorization", admin.token())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"nombres":"Ana","apellidos":"Prueba","email":"%s","password":"Temporal-2026-x","rol":"%s"}
                                """.formatted(correo, rol)))
                .andReturn().getResponse().getStatus();
    }

    private boolean activo(CuentaAdmin cuenta) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject(
                "SELECT activo FROM usuarios WHERE id = ?", Boolean.class, cuenta.id()));
    }

    private String rol(CuentaAdmin cuenta) {
        return jdbcTemplate.queryForObject(
                "SELECT r.nombre FROM usuarios u JOIN roles r ON r.id = u.rol_id WHERE u.id = ?", String.class, cuenta.id());
    }

    private UUID nuevoGimnasio() {
        UUID id = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO gimnasios (id, nombre_comercial, correo, slug) VALUES (?, ?, 'c@integracion.test', ?)",
                id, "Gym admins " + id, "admins-" + id);
        return id;
    }

    private CuentaAdmin cuenta(UUID gimnasioId, String rolNombre, boolean activa) {
        UUID id = UUID.randomUUID();
        String correo = "personal-" + id + "@integracion.test";
        int rolId = jdbcTemplate.queryForObject("SELECT id FROM roles WHERE nombre = ?", Integer.class, rolNombre);
        jdbcTemplate.update("""
                INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo) VALUES (?, ?, ?, 'hash', ?, ?)
                """, id, gimnasioId, correo, rolId, activa);
        jdbcTemplate.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Ana', 'Prueba')",
                id, gimnasioId);
        Rol rol = new Rol();
        rol.setId(rolId);
        rol.setNombre(rolNombre);
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setGimnasioId(gimnasioId);
        usuario.setEmail(correo);
        usuario.setPasswordHash("hash");
        usuario.setRol(rol);
        return new CuentaAdmin(id, correo, "Bearer " + jwtService.generateToken(new UserDetailsImpl(usuario)));
    }
}
