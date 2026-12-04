package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/**
 * HU-74: tras 8 intentos fallidos la cuenta espera 15 minutos (429). CA3: el administrador
 * levanta esa espera y la persona puede volver a intentar en el acto. Pasa por el limitador
 * real en PostgreSQL, así que también comprueba que se borran las mismas claves que cuenta el login.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class DesbloqueoCuentaIntegracionTest extends IntegracionPostgresBase {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtService jwtService;
    @Autowired private WebApplicationContext applicationContext;

    @Test
    void adminDesbloqueaUnaCuentaBloqueadaPorIntentosFallidos() throws Exception {
        MockMvc mockMvc = webAppContextSetup(applicationContext).apply(springSecurity()).build();
        Usuario socio = crearUsuario("ROLE_SOCIO");

        for (int i = 0; i < 8; i++) {
            loginFallido(mockMvc, socio.getEmail()).andExpect(status().isBadRequest());
        }
        loginFallido(mockMvc, socio.getEmail()).andExpect(status().isTooManyRequests());

        // Recepción no puede levantar el bloqueo (CA3 habla del administrador).
        mockMvc.perform(post("/api/usuarios/" + socio.getId() + "/desbloquear")
                        .header("Authorization", token(crearUsuario("ROLE_RECEPCIONISTA"))))
                .andExpect(status().isForbidden());
        loginFallido(mockMvc, socio.getEmail()).andExpect(status().isTooManyRequests());

        mockMvc.perform(post("/api/usuarios/" + socio.getId() + "/desbloquear")
                        .header("Authorization", token(crearUsuario("ROLE_ADMIN"))))
                .andExpect(status().isOk());

        // Vuelve a poder intentar: la clave sigue mal (400 genérico), pero ya no es 429.
        loginFallido(mockMvc, socio.getEmail()).andExpect(status().isBadRequest());
    }

    private ResultActions loginFallido(MockMvc mockMvc, String email) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"password\":\"ClaveIncorrecta1\",\"gimnasioSlug\":\"spartan-gym\"}"));
    }

    private Usuario crearUsuario(String rolNombre) {
        UUID id = UUID.randomUUID();
        String email = rolNombre.toLowerCase().replace("role_", "") + "-" + id + "@integracion.test";
        int rolId = jdbcTemplate.queryForObject("SELECT id FROM roles WHERE nombre = ?", Integer.class, rolNombre);
        jdbcTemplate.update("""
                INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo)
                VALUES (?, ?, ?, 'hash', ?, TRUE)
                """, id, gimnasioPruebasId, email, rolId);
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setGimnasioId(gimnasioPruebasId);
        usuario.setEmail(email);
        usuario.setPasswordHash("hash");
        Rol rol = new Rol();
        rol.setId(rolId);
        rol.setNombre(rolNombre);
        usuario.setRol(rol);
        return usuario;
    }

    private String token(Usuario usuario) {
        return "Bearer " + jwtService.generateToken(new UserDetailsImpl(usuario));
    }
}
