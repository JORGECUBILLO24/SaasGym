package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import ni.edu.uam.GimnasioAPI.services.TenantLookupService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.setup.MockMvcBuilders.webAppContextSetup;

/** Quien administra la plataforma no pertenece a ningún gimnasio: entra sin slug y por su propia puerta. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class LoginPlataformaIntegracionTest extends IntegracionPostgresBase {

    private static final String CLAVE = "ClaveDePrueba123!";

    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TenantLookupService tenantLookupService;
    @Autowired private WebApplicationContext contexto;
    @MockitoBean private NotificacionService notificacionService;

    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @Test
    void entraSinSlug() throws Exception {
        Cuenta cuenta = crearCuenta(Gimnasio.PLATAFORMA_ID, "ROLE_SUPERADMIN", passwordEncoder.encode(CLAVE));

        entrarEnPlataforma(cuenta.correo(), CLAVE)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rol").value("ROLE_SUPERADMIN"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void unaCuentaDeUnGimnasioRecibeLoMismoQueUnaContrasenaMala() throws Exception {
        String hash = passwordEncoder.encode(CLAVE);
        Cuenta deGimnasio = crearCuenta(crearGimnasio(), "ROLE_ADMIN", hash);
        Cuenta dePlataforma = crearCuenta(Gimnasio.PLATAFORMA_ID, "ROLE_SUPERADMIN", hash);

        String rechazo = entrarEnPlataforma(deGimnasio.correo(), CLAVE)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"))
                .andReturn().getResponse().getContentAsString();

        assertThat(entrarEnPlataforma(dePlataforma.correo(), "OtraClave123!").andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString()).isEqualTo(rechazo);
    }

    @Test
    void elSlugReservadoNoSirveDondeSePideUnGimnasio() throws Exception {
        Cuenta cuenta = crearCuenta(Gimnasio.PLATAFORMA_ID, "ROLE_SUPERADMIN", passwordEncoder.encode(CLAVE));

        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).header("Accept", "application/json, application/problem+json")
                        .content("{\"email\":\"%s\",\"password\":\"%s\",\"gimnasioSlug\":\"_plataforma\"}"
                                .formatted(cuenta.correo(), CLAVE)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("GIMNASIO_NO_ENCONTRADO"));
        mvc.perform(get("/api/configuracion").header("X-Gimnasio-Slug", "_plataforma"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/auth/forgot-password").header("X-Gimnasio-Slug", "_plataforma")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"email\":\"" + cuenta.correo() + "\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void ochoFallosHacenEsperarIgualQueEnElLoginNormal() throws Exception {
        String correo = "nadie-" + UUID.randomUUID() + "@integracion.test";
        for (int intento = 0; intento < 8; intento++) {
            entrarEnPlataforma(correo, "Mala12345!").andExpect(status().isBadRequest());
        }

        entrarEnPlataforma(correo, "Mala12345!").andExpect(status().isTooManyRequests());
    }

    @Test
    void unCuerpoEnormeSeRechazaSinLeerlo() throws Exception {
        entrarEnPlataforma("a".repeat(17 * 1024), CLAVE).andExpect(status().isContentTooLarge());
    }

    @Test
    void losProcesosNocturnosNoLaVen() {
        assertThat(tenantLookupService.listarGimnasiosActivos())
                .contains(gimnasioPruebasId)
                .doesNotContain(Gimnasio.PLATAFORMA_ID);
    }

    @Test
    void noSaleEnElListadoDeGimnasiosDeHoy() throws Exception {
        mvc.perform(get("/api/gimnasios").header("Authorization", tokenPlataforma()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", hasItem(gimnasioPruebasId.toString())))
                .andExpect(jsonPath("$[*].id", not(hasItem(Gimnasio.PLATAFORMA_ID.toString()))));
    }

    private ResultActions entrarEnPlataforma(String correo, String password) throws Exception {
        return mvc.perform(post("/api/auth/plataforma/login").contentType(MediaType.APPLICATION_JSON)
                .header("Accept", "application/json, application/problem+json")
                .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(correo, password)));
    }
}
