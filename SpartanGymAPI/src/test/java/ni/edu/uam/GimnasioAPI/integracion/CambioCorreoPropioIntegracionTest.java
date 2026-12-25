package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.dto.LoginRequest;
import ni.edu.uam.GimnasioAPI.dto.RegisterPersonalRequest;
import ni.edu.uam.GimnasioAPI.dto.RegisterRequest;
import ni.edu.uam.GimnasioAPI.services.AuthService;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.services.PersonalService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/**
 * Cambiar el correo propio exige la contraseña actual, con sesión, transacciones y limitador
 * reales: un fallo contado dentro de la transacción que se deshace no contaría nunca.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class CambioCorreoPropioIntegracionTest extends IntegracionPostgresBase {

    private static final String CLAVE = "ClaveDePrueba123!";

    @Autowired private AuthService authService;
    @Autowired private PersonalService personalService;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private WebApplicationContext contexto;
    @MockitoBean private NotificacionService notificacionService;

    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    private static String correoNuevo() {
        return "correo." + UUID.randomUUID() + "@ejemplo.com";
    }

    private String registrarSocio() {
        RegisterRequest request = new RegisterRequest();
        request.setEmail(correoNuevo());
        request.setPassword(CLAVE);
        request.setNombres("Socio");
        request.setApellidos("De Prueba");
        String correo = authService.register(request).getEmail();
        // La registra el personal: nace temporal y aquí se prueba al socio que ya la cambió.
        jdbcTemplate.update("UPDATE usuarios SET debe_cambiar_password = FALSE WHERE email = ?", correo);
        return correo;
    }

    private String registrarRecepcion() {
        RegisterPersonalRequest request = new RegisterPersonalRequest();
        request.setEmail(correoNuevo());
        request.setPassword(CLAVE);
        request.setNombres("Recepción");
        request.setApellidos("De Prueba");
        request.setRol("ROLE_RECEPCIONISTA");
        request.setSucursalId(jdbcTemplate.queryForObject("""
                INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre)
                VALUES (?, ?, 'Managua', 50, '06:00', '22:00') RETURNING id
                """, java.util.UUID.class, gimnasioPruebasId, "Sede " + java.util.UUID.randomUUID()));
        String correo = personalService.registrarPersonal(request).getEmail();
        jdbcTemplate.update("UPDATE usuarios SET debe_cambiar_password = FALSE WHERE email = ?", correo);
        return correo;
    }

    private String sesion(String correo) {
        LoginRequest request = new LoginRequest();
        request.setEmail(correo);
        request.setPassword(CLAVE);
        return "Bearer " + authService.login(request).getToken();
    }

    private ResultActions enviar(String ruta, String token, String cuerpo) throws Exception {
        return mvc.perform(put(ruta)
                .header("Authorization", token)
                .header("Accept", "application/json, application/problem+json;q=0.9, */*;q=0.8")
                .contentType(MediaType.APPLICATION_JSON)
                .content(cuerpo));
    }

    private static String cuerpo(String correo, String password, String telefono) {
        return "{\"email\":\"" + correo + "\",\"telefono\":\"" + telefono + "\""
                + (password == null ? "" : ",\"passwordActual\":\"" + password + "\"") + "}";
    }

    private int cuentas(String correo) {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM usuarios WHERE email = ?", Integer.class, correo);
    }

    private String telefonoDeSocio(String correo) {
        return jdbcTemplate.queryForObject(
                "SELECT s.telefono FROM socios s JOIN usuarios u ON u.id = s.usuario_id WHERE u.email = ?",
                String.class, correo);
    }

    private String telefonoDePersonal(String correo) {
        return jdbcTemplate.queryForObject(
                "SELECT p.telefono FROM personal p JOIN usuarios u ON u.id = p.usuario_id WHERE u.email = ?",
                String.class, correo);
    }

    @Test
    void socio_sinContrasenaOConUnaMalaNoCambiaNada_yConLaBuenaSi() throws Exception {
        String correo = registrarSocio();
        String token = sesion(correo);
        String nuevo = correoNuevo();

        // Una versión anterior de la app: no manda passwordActual.
        enviar("/api/socios/me/contacto", token, cuerpo(nuevo, null, "+505 8888 1111"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("contraseña actual")));
        enviar("/api/socios/me/contacto", token, cuerpo(nuevo, "NoEsLaClave1!", "+505 8888 1111"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("La contraseña actual no es correcta."));
        assertThat(cuentas(nuevo)).isZero();
        assertThat(telefonoDeSocio(correo)).isNull();

        enviar("/api/socios/me/contacto", token, cuerpo(nuevo, CLAVE, "+505 8888 1111"))
                .andExpect(status().isOk());
        assertThat(cuentas(nuevo)).isOne();
        assertThat(telefonoDeSocio(nuevo)).isEqualTo("+505 8888 1111");
    }

    @Test
    void socio_sinCambiarElCorreoNoSePideLaContrasena() throws Exception {
        String correo = registrarSocio();

        enviar("/api/socios/me/contacto", sesion(correo), cuerpo(correo.toUpperCase(), null, "+505 8888 2222"))
                .andExpect(status().isOk());

        assertThat(telefonoDeSocio(correo)).isEqualTo("+505 8888 2222");
    }

    @Test
    void trasOchoFallosHayQueEsperar_tambienConLaBuena_yElContadorEsElDeCambiarPassword() throws Exception {
        String correo = registrarSocio();
        String token = sesion(correo);
        String nuevo = correoNuevo();

        for (int i = 0; i < 8; i++) {
            enviar("/api/socios/me/contacto", token, cuerpo(nuevo, "NoEsLaClave1!", "+505 8888 1111"))
                    .andExpect(status().isBadRequest());
        }
        enviar("/api/socios/me/contacto", token, cuerpo(nuevo, CLAVE, "+505 8888 1111"))
                .andExpect(status().isTooManyRequests());
        mvc.perform(post("/api/auth/cambiar-password")
                        .header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"passwordActual\":\"" + CLAVE + "\",\"passwordNueva\":\"OtraClaveLarga456!\"}"))
                .andExpect(status().isTooManyRequests());
        assertThat(cuentas(nuevo)).isZero();

        // La espera es solo para probar contraseñas: el resto del perfil se sigue pudiendo editar.
        enviar("/api/socios/me/contacto", token, cuerpo(correo, null, "+505 8888 3333"))
                .andExpect(status().isOk());
    }

    @Test
    void personal_mismaRegla() throws Exception {
        String correo = registrarRecepcion();
        String token = sesion(correo);
        String nuevo = correoNuevo();

        enviar("/api/personal/me", token, cuerpo(nuevo, null, "+505 8888 4444"))
                .andExpect(status().isBadRequest());
        enviar("/api/personal/me", token, cuerpo(nuevo, "NoEsLaClave1!", "+505 8888 4444"))
                .andExpect(status().isBadRequest());
        assertThat(cuentas(nuevo)).isZero();
        assertThat(telefonoDePersonal(correo)).isNull();

        enviar("/api/personal/me", token, cuerpo(correo, null, "+505 8888 5555"))
                .andExpect(status().isOk());
        assertThat(telefonoDePersonal(correo)).isEqualTo("+505 8888 5555");

        enviar("/api/personal/me", token, cuerpo(nuevo, CLAVE, "+505 8888 4444"))
                .andExpect(status().isOk());
        assertThat(cuentas(nuevo)).isOne();
    }
}
