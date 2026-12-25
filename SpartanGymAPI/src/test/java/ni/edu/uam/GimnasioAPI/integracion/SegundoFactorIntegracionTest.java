package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.util.Totp;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Quien roba la contraseña de la plataforma no entra sin el código del teléfono. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class SegundoFactorIntegracionTest extends SuscripcionesPostgresBase {

    private static final String RUTA = "/api/plataforma/segundo-factor";
    private Cuenta cuenta;

    @BeforeEach
    void crear() {
        cuenta = crearCuenta(Gimnasio.PLATAFORMA_ID, "ROLE_SUPERADMIN", passwordEncoder.encode(CLAVE));
    }

    @Test
    void sinActivarloSeEntraComoSiempre() throws Exception {
        entrar(CLAVE, null).andExpect(status().isOk());
        pedir(get(RUTA), cuenta.token()).andExpect(jsonPath("$.activo").value(false));
    }

    @Test
    void activadoPideElCodigoYElMismoNoSirveDosVeces() throws Exception {
        byte[] secreto = activar();

        entrar(CLAVE, null).andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("FALTA_CODIGO"));
        entrar(CLAVE, "000000x").andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("CODIGO_INCORRECTO"));
        // Con la contraseña mala no se dice que hay un segundo paso.
        entrar("OtraClave123!", null).andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));

        String codigo = siguiente(secreto);
        entrar(CLAVE, codigo).andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        entrar(CLAVE, codigo).andExpect(status().isForbidden());
    }

    @Test
    void unCodigoDeRespaldoEntraUnaSolaVez() throws Exception {
        iniciar();
        JsonNode activado = json(pedir(post(RUTA + "/activar").content("{\"codigo\":\"%s\"}".formatted(ahora(ultimoSecreto))), cuenta.token())
                .andExpect(status().isOk()));
        assertThat(activado.get("codigos").size()).isEqualTo(8);
        String respaldo = activado.get("codigos").get(0).asString();

        entrar(CLAVE, respaldo).andExpect(status().isOk());
        entrar(CLAVE, respaldo).andExpect(status().isForbidden());
        pedir(get(RUTA), cuenta.token()).andExpect(jsonPath("$.codigosRestantes").value(7));
    }

    @Test
    void ochoCodigosMalosHacenEsperar() throws Exception {
        activar();
        for (int i = 0; i < 8; i++) {
            entrar(CLAVE, "abc" + i).andExpect(status().isForbidden());
        }
        entrar(CLAVE, "abc").andExpect(status().isTooManyRequests());
    }

    @Test
    void ponerloYQuitarloPideLaContrasena() throws Exception {
        pedir(post(RUTA + "/iniciar").content("{\"password\":\"mala\"}"), cuenta.token()).andExpect(status().isBadRequest());
        byte[] secreto = activar();
        pedir(post(RUTA + "/iniciar").content("{\"password\":\"%s\"}".formatted(CLAVE)), cuenta.token()).andExpect(status().isConflict());

        pedir(post(RUTA + "/desactivar").content("{\"password\":\"%s\",\"codigo\":\"1\"}".formatted(CLAVE)), cuenta.token()).andExpect(status().isForbidden());
        pedir(post(RUTA + "/desactivar").content("{\"password\":\"%s\",\"codigo\":\"%s\"}".formatted(CLAVE, siguiente(secreto))), cuenta.token())
                .andExpect(status().isOk());
        entrar(CLAVE, null).andExpect(status().isOk());
    }

    @Test
    void elSecretoNoQuedaLegibleEnLaBaseYNadieMasLoToca() throws Exception {
        activar();
        String guardado = jdbc.queryForObject("SELECT secreto FROM segundo_factor WHERE usuario_id = ?", String.class, cuenta.id());
        assertThat(guardado).doesNotContain(Totp.base32(ultimoSecreto));

        Cuenta admin = crearCuenta(crearGimnasio(), "ROLE_ADMIN");
        pedir(get(RUTA), admin.token()).andExpect(status().isForbidden());
    }

    // ---------- Utilidades ----------

    private byte[] ultimoSecreto;

    private void iniciar() throws Exception {
        JsonNode inicio = json(pedir(post(RUTA + "/iniciar").content("{\"password\":\"%s\"}".formatted(CLAVE)), cuenta.token()).andExpect(status().isOk()));
        assertThat(inicio.get("uri").asString()).startsWith("otpauth://totp/").contains(inicio.get("secreto").asString());
        ultimoSecreto = Totp.deBase32(inicio.get("secreto").asString());
        // Sin confirmar un código todavía no se exige: nadie se queda fuera a medias.
        entrar(CLAVE, null).andExpect(status().isOk());
    }

    private byte[] activar() throws Exception {
        iniciar();
        pedir(post(RUTA + "/activar").content("{\"codigo\":\"%s\"}".formatted(ahora(ultimoSecreto))), cuenta.token()).andExpect(status().isOk());
        return ultimoSecreto;
    }

    private static String ahora(byte[] secreto) {
        return Totp.codigo(secreto, Totp.paso(Instant.now()));
    }

    /** El del paso que sigue: el actual ya se gastó al activar. */
    private static String siguiente(byte[] secreto) {
        return Totp.codigo(secreto, Totp.paso(Instant.now()) + 1);
    }

    private ResultActions entrar(String clave, String codigo) throws Exception {
        return mvc.perform(post("/api/auth/plataforma/login").header("Accept", PROBLEMA).header("X-Forwarded-For", UUID.randomUUID().toString())
                .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                .content("{\"email\":\"%s\",\"password\":\"%s\",\"codigo\":%s}".formatted(cuenta.correo(), clave, codigo == null ? "null" : "\"" + codigo + "\"")));
    }
}
