package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Con IMC menor de 16 se responde con un error para la app, pero el peso no se pierde. */
class ObjetivoPesoMuyBajoIntegracionTest extends SuscripcionesPostgresBase {

    @Test
    void elPesoQuedaGuardadoAunqueNoSeDevuelvanNumeros() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta cuenta = crearCuenta(gimnasio, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos) VALUES (?, ?, 'Ana', 'Prueba')",
                cuenta.id(), gimnasio);

        pedir(post("/api/objetivo-fisico").content("{\"alturaCm\":175,\"pesoKg\":45,\"edad\":30,\"sexo\":\"FEMENINO\",\"objetivo\":\"BAJAR_PESO\"}"), cuenta.token())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.codigo").value("PESO_MUY_BAJO"));

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objetivos_fisicos WHERE gimnasio_id = ?", Integer.class, gimnasio)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM controles_biometricos WHERE gimnasio_id = ?", Integer.class, gimnasio)).isEqualTo(1);
    }
}
