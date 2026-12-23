package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El QR de recepción solo vale para los socios de su gimnasio. */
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
