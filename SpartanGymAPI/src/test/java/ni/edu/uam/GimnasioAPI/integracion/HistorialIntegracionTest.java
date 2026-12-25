package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Quién cambió qué: cada cambio del personal que salió bien queda una vez, con lo de antes y lo de después. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class HistorialIntegracionTest extends GimnasioDePruebaBase {

    @Test
    void cambiarUnPrecioDejaElDeAntesYElDeDespues() throws Exception {
        pedir(put("/api/membresias/tipos/" + mensual).content("{\"nombre\":\"Mensual\",\"duracionDias\":30,\"precio\":950}"), admin.token())
                .andExpect(status().isOk());
        JsonNode fila = ultimo();
        assertThat(fila.get("quien").asString()).isEqualTo(admin.correo());
        assertThat(fila.get("accion").asString()).isEqualTo("Cambió un plan de membresía");
        assertThat(fila.get("sobre").asString()).isEqualTo("Mensual");
        assertThat(fila.get("cambios").toString()).contains("{\"campo\":\"Precio\",\"antes\":\"900.00\",\"despues\":\"950.00\"}").doesNotContain("Nombre");
    }

    @Test
    void cobrarYAnularQuedanConQuienLoHizo() throws Exception {
        String pago = cobrar(socio, mensual, "Efectivo", recepcion);
        assertThat(ultimo().get("quien").asString()).isEqualTo(recepcion.correo());
        assertThat(ultimo().get("sobre").asString()).startsWith("MEM-").endsWith(" de Ana Prueba");
        anular("/api/pagos/" + pago, "Se equivocó de socio", admin).andExpect(status().isOk());
        assertThat(ultimo().get("accion").asString()).isEqualTo("Anuló un cobro");
        assertThat(ultimo().get("cambios").toString()).contains("Se equivocó de socio");
    }

    @Test
    void laConfiguracionDiceQueCampoCambioSinGuardarImagenes() throws Exception {
        pedir(put("/api/configuracion").content("{\"gymName\":\"Uno " + gimnasio + "\"}"), admin.token()).andExpect(status().isOk());
        pedir(put("/api/configuracion").content("{\"gymName\":\"Dos " + gimnasio + "\",\"appLogo\":\"data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==\"}"), admin.token())
                .andExpect(status().isOk());
        String cambios = ultimo().get("cambios").toString();
        assertThat(cambios).contains("\"antes\":\"Uno " + gimnasio + "\",\"despues\":\"Dos " + gimnasio + "\"").contains("(imagen)").doesNotContain("base64");
    }

    @Test
    void ponerUnaContrasenaSeAnotaPeroNoLaContrasena() throws Exception {
        pedir(put("/api/usuarios/" + socio + "/password").content("{\"password\":\"" + CLAVE + "\"}"), recepcion.token())
                .andExpect(status().is2xxSuccessful());
        assertThat(ultimo().get("accion").asString()).isEqualTo("Puso una contraseña nueva");
        assertThat(ultimo().get("sobre").asString()).isEqualTo("Ana Prueba");
        assertThat(ultimo().toString()).doesNotContain(CLAVE).doesNotContain("$2a$");
    }

    @Test
    void loQueFallaOSeRepiteNoSeAnotaOtraVez() throws Exception {
        mandar("/api/membresias/tipos", "{\"nombre\":\"\",\"duracionDias\":30,\"precio\":1}", admin).andExpect(status().is4xxClientError());
        assertThat(filas()).isEmpty();
        String cuerpo = "{\"idSocio\":\"%s\",\"idTipoMembresia\":%d,\"metodoPago\":\"Efectivo\"}".formatted(socio, mensual);
        String clave = UUID.randomUUID().toString();
        for (int i = 0; i < 2; i++) {
            pedir(post("/api/pagos/renovar").header("Idempotency-Key", clave).content(cuerpo), recepcion.token()).andExpect(status().isOk());
        }
        assertThat(filas()).hasSize(1);
    }

    @Test
    void seBuscaPorTextoYPorFechaYCadaGimnasioVeElSuyo() throws Exception {
        vender(agua, 1, "Efectivo", recepcion);
        cobrar(socio, mensual, "Efectivo", recepcion);
        assertThat(leer("/api/historial?texto=VENTA", admin).get("registros")).hasSize(1);
        assertThat(leer("/api/historial?texto=%25", admin).get("registros")).isEmpty();
        assertThat(leer("/api/historial?hasta=2000-01-01", admin).get("registros")).isEmpty();
        long primero = filas().get(0).get("id").asLong();
        assertThat(leer("/api/historial?antesDe=" + primero, admin).get("registros")).hasSize(1);

        Cuenta ajeno = crearCuenta(crearGimnasio(), "ROLE_ADMIN");
        assertThat(leer("/api/historial", ajeno).get("registros")).isEmpty();
        pedir(get("/api/historial"), recepcion.token()).andExpect(status().isForbidden());
        pedir(get("/api/historial"), cuentaSocio.token()).andExpect(status().isForbidden());
    }

    private JsonNode filas() throws Exception {
        return leer("/api/historial", admin).get("registros");
    }

    private JsonNode ultimo() throws Exception {
        return filas().get(0);
    }
}
