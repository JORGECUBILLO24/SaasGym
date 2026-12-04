package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class NotificacionLecturaIntegracionTest extends IntegracionPostgresBase {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtService jwtService;
    @Autowired private WebApplicationContext applicationContext;
    @Autowired private ObjectMapper objectMapper;

    @Test
    void marcarAvisoGlobalComoLeidoSoloLoMarcaParaElUsuarioActual() throws Exception {
        Usuario usuarioA = crearUsuario();
        Usuario usuarioB = crearUsuario();
        UUID notificacionId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO notificaciones
                    (id, gimnasio_id, tipo, titulo, mensaje, leida, fecha_creacion)
                VALUES (?, ?, 'General', 'Aviso de prueba', 'Mensaje de prueba', FALSE, CURRENT_TIMESTAMP)
                """, notificacionId, gimnasioPruebasId);
        MockMvc mockMvc = webAppContextSetup(applicationContext).apply(springSecurity()).build();

        mockMvc.perform(patch("/api/operacion/notificaciones/{id}/leer", notificacionId)
                        .header("Authorization", token(usuarioA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leida").value(true));

        assertTrue(leidaEnRespuesta(mockMvc, usuarioA, notificacionId));
        assertFalse(leidaEnRespuesta(mockMvc, usuarioB, notificacionId));
        assertEquals(Boolean.FALSE, jdbcTemplate.queryForObject(
                "SELECT leida FROM notificaciones WHERE id = ?", Boolean.class, notificacionId));
        assertEquals(1, jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM notificacion_lecturas
                WHERE notificacion_id = ? AND usuario_id = ? AND gimnasio_id = ?
                """, Integer.class, notificacionId, usuarioA.getId(), gimnasioPruebasId));
    }

    private boolean leidaEnRespuesta(MockMvc mockMvc, Usuario usuario, UUID notificacionId) throws Exception {
        MvcResult resultado = mockMvc.perform(get("/api/operacion/notificaciones")
                        .header("Authorization", token(usuario)))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode notificaciones = objectMapper.readTree(resultado.getResponse().getContentAsString());
        for (JsonNode notificacion : notificaciones) {
            if (notificacionId.toString().equals(notificacion.get("id").asString())) {
                return notificacion.get("leida").asBoolean();
            }
        }
        throw new AssertionError("No se encontró la notificación de prueba en la respuesta");
    }

    private Usuario crearUsuario() {
        UUID id = UUID.randomUUID();
        String email = "notificacion-" + id + "@integracion.test";
        int rolId = jdbcTemplate.queryForObject(
                "SELECT id FROM roles WHERE nombre = 'ROLE_ADMIN'", Integer.class);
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
        rol.setNombre("ROLE_ADMIN");
        usuario.setRol(rol);
        return usuario;
    }

    private String token(Usuario usuario) {
        return "Bearer " + jwtService.generateToken(new UserDetailsImpl(usuario));
    }
}
