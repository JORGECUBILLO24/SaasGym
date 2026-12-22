package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/** Con sesiones de verdad: quien administra la plataforma y quien está en un gimnasio no se cruzan. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class FronteraPlataformaIntegracionTest extends IntegracionPostgresBase {

    private static final String CLAVE = "ClaveDePrueba123!";
    private static final String PROBLEMA = "application/json, application/problem+json";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private WebApplicationContext contexto;
    @MockitoBean private NotificacionService notificacionService;

    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @Test
    void laSesionDePlataformaSoloSirveEnPlataforma() throws Exception {
        String plataforma = tokenPlataforma();

        pedir(get("/api/plataforma/gimnasios"), plataforma).andExpect(status().isOk());
        for (String ruta : List.of("/api/socios", "/api/personal", "/api/sucursales", "/api/operacion/me",
                "/api/catalogo/ejercicios", "/api/reportes/resumen", "/api/cuentas-bancarias", "/api/membresias/tipos")) {
            pedir(get(ruta), plataforma).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("ACCESO_DENEGADO"));
        }
    }

    @Test
    void desdeLaPlataformaNoSeCreaPersonal() throws Exception {
        String correo = "nuevo-" + UUID.randomUUID() + "@integracion.test";

        pedir(post("/api/personal/registrar").contentType(MediaType.APPLICATION_JSON).content("""
                {"nombres":"Ana","apellidos":"Prueba","email":"%s","password":"%s","rol":"ADMIN"}
                """.formatted(correo, CLAVE)), tokenPlataforma()).andExpect(status().isForbidden());

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuarios WHERE email = ?", Integer.class, correo)).isZero();
    }

    @Test
    void superadminDentroDeUnGimnasioSoloEsAdminDeEseGimnasio() throws Exception {
        UUID suyo = crearGimnasio();
        UUID ajeno = crearGimnasio();
        UUID socioSuyo = socio(suyo);
        UUID socioAjeno = socio(ajeno);
        String superadmin = crearCuenta(suyo, "ROLE_SUPERADMIN").token();

        pedir(get("/api/socios"), superadmin).andExpect(status().isOk())
                .andExpect(content(socioSuyo, true)).andExpect(content(socioAjeno, false));
        pedir(get("/api/socios/estado/{id}", socioAjeno), superadmin).andExpect(status().isNotFound());
        pedir(get("/api/plataforma/gimnasios"), superadmin).andExpect(status().isForbidden());
        pedir(patch("/api/plataforma/gimnasios/{id}/estado", ajeno)
                .contentType(MediaType.APPLICATION_JSON).content("{\"activo\":false}"), superadmin)
                .andExpect(status().isForbidden());
        assertThat(jdbc.queryForObject("SELECT activo FROM gimnasios WHERE id = ?", Boolean.class, ajeno)).isTrue();
    }

    @Test
    void elInicioDeSesionYLaCuentaDicenAdministradorMientrasSigaEnSuGimnasio() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta superadmin = crearCuenta(gimnasio, "ROLE_SUPERADMIN", passwordEncoder.encode(CLAVE));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\",\"gimnasioSlug\":\"gym-%s\"}"
                                .formatted(superadmin.correo(), CLAVE, gimnasio)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("ROLE_ADMIN"));
        pedir(get("/api/operacion/me"), superadmin.token()).andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("ROLE_ADMIN"));
    }

    @Test
    void unaCuentaDeLaPlataformaQueNoEsSuperadminNoSirveParaNada() throws Exception {
        for (String rol : List.of("ROLE_ADMIN", "ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR", "ROLE_SOCIO")) {
            Cuenta colada = crearCuenta(Gimnasio.PLATAFORMA_ID, rol, passwordEncoder.encode(CLAVE));

            pedir(get("/api/personal"), colada.token()).andExpect(status().isUnauthorized());
            pedir(get("/api/plataforma/gimnasios"), colada.token()).andExpect(status().isUnauthorized());
            entrarEnPlataforma(colada.correo(), null).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
        }
    }

    @Test
    void conUnaSesionDePlataformaAbiertaNoEntranCuentasDeGimnasios() throws Exception {
        String hash = passwordEncoder.encode(CLAVE);
        Cuenta admin = crearCuenta(crearGimnasio(), "ROLE_ADMIN", hash);
        Cuenta superadminDeGimnasio = crearCuenta(crearGimnasio(), "ROLE_SUPERADMIN", hash);
        String plataforma = tokenPlataforma();

        for (Cuenta cuenta : List.of(admin, superadminDeGimnasio)) {
            entrarEnPlataforma(cuenta.correo(), plataforma).andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
        }
    }

    @Test
    void elAdminNoVeNiTocaLaCuentaDePlataforma() throws Exception {
        Cuenta plataforma = crearCuenta(Gimnasio.PLATAFORMA_ID, "ROLE_SUPERADMIN");
        String admin = crearCuenta(crearGimnasio(), "ROLE_ADMIN").token();

        pedir(get("/api/personal"), admin).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem(plataforma.id().toString()))));
        for (MockHttpServletRequestBuilder intento : gestionDe(plataforma.id())) {
            pedir(intento, admin).andExpect(status().isNotFound());
        }
        sinCambios(plataforma, "ROLE_SUPERADMIN");
    }

    @Test
    void otroAdminNoPuedeTocarLaCuentaSuperadmin() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta superadmin = crearCuenta(gimnasio, "ROLE_SUPERADMIN");
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Ana', 'Prueba')",
                superadmin.id(), gimnasio);
        String admin = crearCuenta(gimnasio, "ROLE_ADMIN").token();

        for (MockHttpServletRequestBuilder intento : gestionDe(superadmin.id())) {
            pedir(intento, admin).andExpect(status().isForbidden());
        }
        sinCambios(superadmin, "ROLE_SUPERADMIN");
    }

    /** Todo lo que un administrador puede hacerle a una cuenta de su gimnasio. */
    private static List<MockHttpServletRequestBuilder> gestionDe(UUID id) {
        return List.of(
                put("/api/usuarios/{id}/password", id).content("{\"password\":\"OtraClave123!\"}"),
                post("/api/usuarios/{id}/password-reset-link", id).content("{}"),
                post("/api/usuarios/{id}/desbloquear", id).content("{}"),
                patch("/api/personal/{id}/rol", id).content("{\"rol\":\"ENTRENADOR\"}"),
                patch("/api/personal/{id}/sucursal", id).content("{\"sucursalId\":null}"),
                delete("/api/personal/{id}", id));
    }

    private void sinCambios(Cuenta cuenta, String rol) {
        assertThat(jdbc.queryForObject("""
                SELECT u.password_hash || '|' || r.nombre || '|' || u.activo || '|' || u.auth_version
                  FROM usuarios u JOIN roles r ON r.id = u.rol_id WHERE u.id = ?
                """, String.class, cuenta.id())).isEqualTo("hash|" + rol + "|true|0");
    }

    private ResultActions pedir(MockHttpServletRequestBuilder peticion, String token) throws Exception {
        return mvc.perform(peticion.header("Authorization", token).header("Accept", PROBLEMA)
                .contentType(MediaType.APPLICATION_JSON));
    }

    private ResultActions entrarEnPlataforma(String correo, String sesionAbierta) throws Exception {
        MockHttpServletRequestBuilder peticion = post("/api/auth/plataforma/login").header("Accept", PROBLEMA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(correo, CLAVE));
        return mvc.perform(sesionAbierta == null ? peticion : peticion.header("Authorization", sesionAbierta));
    }

    private static org.springframework.test.web.servlet.ResultMatcher content(UUID id, boolean esta) {
        return resultado -> assertThat(resultado.getResponse().getContentAsString().contains(id.toString())).isEqualTo(esta);
    }

    private UUID socio(UUID gimnasio) {
        UUID id = crearCuenta(gimnasio, "ROLE_SOCIO").id();
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Socio', 'Prueba')", id, gimnasio);
        return id;
    }
}
