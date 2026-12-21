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
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/**
 * Con varios gimnasios cada uno tiene su fila de configuración con id = 1. Guardar la de uno no
 * puede chocar con la del otro (antes respondía 500: "Duplicate identifier ... ConfiguracionApp#1").
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class ConfiguracionGuardarIntegracionTest extends IntegracionPostgresBase {

    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private JwtService jwtService;
    @Autowired private WebApplicationContext applicationContext;
    @org.springframework.test.context.bean.override.mockito.MockitoBean
    private ni.edu.uam.GimnasioAPI.services.NotificacionService notificacionService;

    @Test
    void cadaGimnasioGuardaSuConfiguracionAunqueOtroTengaLaSuya() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UUID gimnasioA = UUID.randomUUID();
        UUID gimnasioB = UUID.randomUUID();
        insertarGimnasio(gimnasioA, "Gym A " + sufijo, "conf-a-" + sufijo);
        insertarGimnasio(gimnasioB, "Gym B " + sufijo, "conf-b-" + sufijo);
        jdbcTemplate.update("INSERT INTO configuracion_app (gimnasio_id, id, configuracion_json) VALUES (?, 1, '{\"gymName\":\"A\"}')", gimnasioA);
        jdbcTemplate.update("INSERT INTO configuracion_app (gimnasio_id, id, configuracion_json) VALUES (?, 1, '{\"gymName\":\"B\"}')", gimnasioB);

        String adminA = token(gimnasioA, "ROLE_ADMIN", "admin-a-" + sufijo);
        MockMvc mockMvc = webAppContextSetup(applicationContext).apply(springSecurity()).build();

        mockMvc.perform(put("/api/configuracion").header("Authorization", adminA)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"+505 8888 1111\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/configuracion").header("Authorization", adminA)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk());

        // La del otro gimnasio no se toca.
        assertThat(jdbcTemplate.queryForObject(
                "SELECT configuracion_json FROM configuracion_app WHERE gimnasio_id = ?", String.class, gimnasioB))
                .contains("\"B\"");
    }

    @Test
    void elGimnasioSinConfiguracionLaCreaAlGuardar() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UUID gimnasio = UUID.randomUUID();
        UUID otro = UUID.randomUUID();
        insertarGimnasio(gimnasio, "Gym nuevo " + sufijo, "conf-n-" + sufijo);
        insertarGimnasio(otro, "Gym otro " + sufijo, "conf-o-" + sufijo);
        jdbcTemplate.update("INSERT INTO configuracion_app (gimnasio_id, id, configuracion_json) VALUES (?, 1, '{}')", otro);

        MockMvc mockMvc = webAppContextSetup(applicationContext).apply(springSecurity()).build();
        mockMvc.perform(put("/api/configuracion").header("Authorization", token(gimnasio, "ROLE_ADMIN", "admin-n-" + sufijo))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"+505 2222 3333\"}"))
                .andExpect(status().isOk());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM configuracion_app WHERE gimnasio_id = ?", Integer.class, gimnasio)).isEqualTo(1);
    }

    @Test
    void elAdminGuardaNombreLogoColoresYMoneda() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UUID gimnasio = UUID.randomUUID();
        insertarGimnasio(gimnasio, "Gym viejo " + sufijo, "conf-m-" + sufijo);
        guardarDirecto(gimnasio, "{\"gymName\":\"Gym viejo " + sufijo + "\",\"accentColor\":\"#e50914\",\"currency\":\"USD\"}");
        String admin = token(gimnasio, "ROLE_ADMIN", "admin-m-" + sufijo);
        String nombre = "Gym nuevo " + sufijo;

        guardar(admin, "{\"gymName\":\"  " + nombre + " \",\"logoPrincipal\":\"/imagenes/logo.webp\","
                + "\"accentColor\":\"#112233\",\"currency\":\"NIO\"}", 200);

        mockMvc().perform(get("/api/configuracion").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gymName").value(nombre))
                .andExpect(jsonPath("$.logoPrincipal").value("/imagenes/logo.webp"))
                .andExpect(jsonPath("$.accentColor").value("#112233"))
                .andExpect(jsonPath("$.currency").value("NIO"));
        // La app y el panel de la plataforma leen el nombre de la tabla de gimnasios.
        assertThat(nombreComercial(gimnasio)).isEqualTo(nombre);
    }

    @Test
    void elNombreDeOtroGimnasioSeRechazaYNoGuardaNada() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UUID gimnasio = UUID.randomUUID();
        UUID otro = UUID.randomUUID();
        insertarGimnasio(gimnasio, "Gym uno " + sufijo, "conf-u-" + sufijo);
        insertarGimnasio(otro, "Gym Dos " + sufijo, "conf-d-" + sufijo);
        guardarDirecto(gimnasio, "{\"gymName\":\"Gym uno " + sufijo + "\",\"phone\":\"1\"}");

        guardar(token(gimnasio, "ROLE_ADMIN", "admin-u-" + sufijo),
                "{\"gymName\":\" gym dos " + sufijo + "\",\"phone\":\"2\"}", 409);

        assertThat(nombreComercial(gimnasio)).isEqualTo("Gym uno " + sufijo);
        assertThat(configuracion(gimnasio)).contains("Gym uno").contains("\"1\"").doesNotContain("gym dos");
    }

    @Test
    void siNoCambiaElNombreSePuedeGuardarLoDemasAunqueYaCoincidaConOtro() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UUID gimnasio = UUID.randomUUID();
        UUID otro = UUID.randomUUID();
        insertarGimnasio(gimnasio, "Gym propio " + sufijo, "conf-p-" + sufijo);
        insertarGimnasio(otro, "Gym repetido " + sufijo, "conf-r-" + sufijo);
        guardarDirecto(gimnasio, "{\"gymName\":\"Gym repetido " + sufijo + "\"}");

        guardar(token(gimnasio, "ROLE_ADMIN", "admin-p-" + sufijo),
                "{\"gymName\":\"Gym repetido " + sufijo + "\",\"phone\":\"2\"}", 200);

        assertThat(nombreComercial(gimnasio)).isEqualTo("Gym propio " + sufijo);
    }

    @Test
    void guardarSinMandarLaMarcaNoLaBorra() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UUID gimnasio = UUID.randomUUID();
        insertarGimnasio(gimnasio, "Gym marca " + sufijo, "conf-s-" + sufijo);
        guardarDirecto(gimnasio, "{\"gymName\":\"Gym marca " + sufijo + "\",\"accentColor\":\"#112233\"}");

        guardar(token(gimnasio, "ROLE_ADMIN", "admin-s-" + sufijo), "{\"phone\":\"2\"}", 200);

        assertThat(configuracion(gimnasio)).contains("Gym marca " + sufijo).contains("#112233");
    }

    @Test
    void sinSlugSeLeeLaConfiguracionDelGimnasioDeLaSesion() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UUID gimnasio = UUID.randomUUID();
        insertarGimnasio(gimnasio, "Gym sesion " + sufijo, "conf-e-" + sufijo);
        guardarDirecto(gimnasio, "{\"gymName\":\"Gym sesion " + sufijo + "\"}");

        // La página de configuración manda el slug vacío para no leer la de otro gimnasio.
        mockMvc().perform(get("/api/configuracion").header("X-Gimnasio-Slug", "")
                        .header("Authorization", token(gimnasio, "ROLE_ADMIN", "admin-e-" + sufijo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gymName").value("Gym sesion " + sufijo));
    }

    @Test
    void unNombreVacioODemasiadoLargoSeRechaza() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UUID gimnasio = UUID.randomUUID();
        insertarGimnasio(gimnasio, "Gym largo " + sufijo, "conf-l-" + sufijo);
        String admin = token(gimnasio, "ROLE_ADMIN", "admin-l-" + sufijo);

        guardar(admin, "{\"gymName\":\"   \"}", 400);
        guardar(admin, "{\"gymName\":\"" + "x".repeat(151) + "\"}", 400);

        assertThat(nombreComercial(gimnasio)).isEqualTo("Gym largo " + sufijo);
    }

    @Test
    void recepcionNoEditaLaConfiguracion() throws Exception {
        String sufijo = UUID.randomUUID().toString();
        UUID gimnasio = UUID.randomUUID();
        insertarGimnasio(gimnasio, "Gym recepcion " + sufijo, "conf-c-" + sufijo);

        guardar(token(gimnasio, "ROLE_RECEPCIONISTA", "recepcion-" + sufijo), "{\"gymName\":\"Otro\"}", 403);
    }

    private MockMvc mockMvc() {
        return webAppContextSetup(applicationContext).apply(springSecurity()).build();
    }

    private void guardar(String autorizacion, String cuerpo, int estado) throws Exception {
        mockMvc().perform(put("/api/configuracion").header("Authorization", autorizacion)
                        .contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().is(estado));
    }

    private void guardarDirecto(UUID gimnasio, String json) {
        jdbcTemplate.update("INSERT INTO configuracion_app (gimnasio_id, id, configuracion_json) VALUES (?, 1, ?)", gimnasio, json);
    }

    private String nombreComercial(UUID gimnasio) {
        return jdbcTemplate.queryForObject("SELECT nombre_comercial FROM gimnasios WHERE id = ?", String.class, gimnasio);
    }

    private String configuracion(UUID gimnasio) {
        return jdbcTemplate.queryForObject("SELECT configuracion_json FROM configuracion_app WHERE gimnasio_id = ?", String.class, gimnasio);
    }

    private String token(UUID gimnasio, String rolNombre, String prefijo) {
        UUID id = UUID.randomUUID();
        String correo = prefijo + "@integracion.test";
        int rolId = jdbcTemplate.queryForObject("SELECT id FROM roles WHERE nombre = ?", Integer.class, rolNombre);
        jdbcTemplate.update("""
                INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo)
                VALUES (?, ?, ?, 'hash', ?, TRUE)
                """, id, gimnasio, correo, rolId);
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setGimnasioId(gimnasio);
        usuario.setEmail(correo);
        usuario.setPasswordHash("hash");
        Rol rol = new Rol();
        rol.setId(rolId);
        rol.setNombre(rolNombre);
        usuario.setRol(rol);
        return "Bearer " + jwtService.generateToken(new UserDetailsImpl(usuario));
    }

    private void insertarGimnasio(UUID id, String nombre, String slug) {
        jdbcTemplate.update("""
                INSERT INTO gimnasios (id, nombre_comercial, correo, slug)
                VALUES (?, ?, ?, ?)
                """, id, nombre, "contacto-" + slug + "@integracion.test", slug);
    }
}
