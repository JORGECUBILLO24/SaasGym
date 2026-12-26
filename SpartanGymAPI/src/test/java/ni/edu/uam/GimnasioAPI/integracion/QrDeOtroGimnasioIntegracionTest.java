package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Se entra escaneando el QR del gimnasio, y solo vale para sus socios. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class QrDeOtroGimnasioIntegracionTest extends SuscripcionesPostgresBase {

    @Test
    void elQrDeUnGimnasioNoRegistraLaEntradaDeUnSocioDeOtroNiQuedaGastado() throws Exception {
        UUID uno = crearGimnasio();
        UUID otro = crearGimnasio();
        String recepcion = crearCuenta(uno, "ROLE_RECEPCIONISTA").token();
        Cuenta propio = socio(uno);
        Cuenta ajeno = socio(otro);
        String qr = objectMapper.readTree(pedir(get("/api/asistencias/qr-validacion"), recepcion)
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asString();

        String error = escanear(qr, ajeno).andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertThat(error).contains("QR inválido para este gimnasio.");
        assertThat(entradas(ajeno)).isZero();

        escanear(qr, propio).andExpect(status().isOk());
        assertThat(entradas(propio)).isEqualTo(1);
    }

    /** La API no da ni lee un código del socio: el que se escanea siempre es el del gimnasio. */
    @Test
    void elSocioNoTieneUnCodigoPropio() throws Exception {
        UUID gimnasio = crearGimnasio();
        String recepcion = crearCuenta(gimnasio, "ROLE_RECEPCIONISTA").token();
        String socio = socio(gimnasio).token();
        for (String ruta : List.of("/api/asistencias", "/api/asistencia")) {
            pedir(get(ruta + "/qr-activo"), socio).andExpect(status().isNotFound());
            pedir(post(ruta + "/check-in-qr").content("{\"token\":\"cualquiera\"}"), recepcion).andExpect(status().isNotFound());
        }
    }

    private Cuenta socio(UUID gimnasio) {
        Cuenta cuenta = crearCuenta(gimnasio, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, estado_acceso) VALUES (?, ?, 'Socio', 'Prueba', 'Activo')",
                cuenta.id(), gimnasio);
        return cuenta;
    }

    private int entradas(Cuenta socio) {
        return jdbc.queryForObject("SELECT count(*) FROM asistencias WHERE socio_id = ?", Integer.class, socio.id());
    }

    private ResultActions escanear(String qr, Cuenta socio) throws Exception {
        return pedir(post("/api/asistencias/check-in-qr-web").content("{\"token\":\"" + qr + "\"}"), socio.token());
    }
}
