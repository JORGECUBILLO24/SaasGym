package ni.edu.uam.GimnasioAPI.integracion;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lo que ve cualquiera en la página principal, sin sesión ni gimnasio. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class ProductoIntegracionTest extends SuscripcionesPostgresBase {

    @BeforeEach
    @AfterEach
    void vaciar() {
        jdbc.update("""
                UPDATE producto_ajustes SET correo = NULL, whatsapp = NULL, politica_reembolso = NULL, politica_publicada = FALSE,
                       politica_cambiada_el = NULL, actualizado_por_correo = NULL, actualizado_en = NULL
                """);
        jdbc.update("DELETE FROM promociones_plataforma");
        jdbc.update("UPDATE planes_plataforma SET publico = FALSE");
    }

    @Test
    void sinLlenarNadaNoEnsenaNada() throws Exception {
        JsonNode producto = publico();
        assertThat(producto.get("contacto").get("correo").isNull()).isTrue();
        assertThat(producto.get("planes")).isEmpty();
        assertThat(producto.get("politicaReembolso").isNull()).isTrue();
    }

    @Test
    void salenLosPlanesPublicosYNoLosEspecialesNiLosRetirados() throws Exception {
        String publico = plan("20", "USD", true, true);
        plan("5", "USD", false, true);
        plan("7", "USD", true, false);

        JsonNode planes = publico().get("planes");
        assertThat(planes).hasSize(1);
        assertThat(planes.get(0).get("id").asString()).isEqualTo(publico);
        // Cuántos clientes hay en cada plan no es asunto de quien visita.
        assertThat(planes.get(0).propertyNames()).containsExactlyInAnyOrder("id", "nombre", "descripcion", "precio", "moneda",
                "maxSucursales", "maxPersonal", "maxSocios", "modulos", "promocion");
        assertThat(planes.get(0).get("promocion").isNull()).isTrue();
    }

    @Test
    void cadaPlanLlevaLaPromocionQueMasLeRebaja() throws Exception {
        String dolares = plan("20", "USD", true, true);
        plan("500", "NIO", true, true);
        promocion("Diez", "PORCENTAJE", "10", "null", "");
        promocion("Ocho", "MONTO", "8", "\"USD\"", ",\"meses\":3,\"terminaEl\":\"" + HOY + "\"");
        promocion("Secreta", "PORCENTAJE", "90", "null", ",\"publica\":false");
        promocion("Futura", "PORCENTAJE", "95", "null", ",\"empiezaEl\":\"" + HOY.plusDays(1) + "\"");

        for (JsonNode plan : publico().get("planes")) {
            JsonNode promocion = plan.get("promocion");
            boolean enDolares = plan.get("id").asString().equals(dolares);
            assertThat(promocion.get("nombre").asString()).isEqualTo(enDolares ? "Ocho" : "Diez");
            assertThat(promocion.get("precio").asDouble()).isEqualTo(enDolares ? 12 : 450);
        }
        es(HOY.plusDays(1));
        assertThat(publico().toString()).contains("Futura").doesNotContain("Ocho", "Secreta");
    }

    @Test
    void laPoliticaSePublicaCompletaOEsperaComoBorrador() throws Exception {
        guardar("ventas@ejemplo.test", "50555550100", "Tienes [número de días] días.", true).andExpect(status().isBadRequest());
        guardar(null, null, " ", true).andExpect(status().isBadRequest());

        guardar("ventas@ejemplo.test", "50555550100", "Tienes [número de días] días.", false).andExpect(status().isOk());
        assertThat(publico().get("politicaReembolso").isNull()).isTrue();
        assertThat(publico().get("contacto").get("whatsapp").asString()).isEqualTo("50555550100");

        guardar("ventas@ejemplo.test", null, "Tienes 7 días.", true).andExpect(status().isOk());
        es(HOY.plusDays(5));
        guardar("otro@ejemplo.test", null, "Tienes 7 días.", true).andExpect(status().isOk());
        JsonNode politica = publico().get("politicaReembolso");
        assertThat(politica.get("texto").asString()).isEqualTo("Tienes 7 días.");
        assertThat(politica.get("cambiadaEl").asString()).isEqualTo(HOY.toString());
        // Quién la escribió es solo para la plataforma.
        assertThat(publico().toString()).doesNotContain(plataforma.correo());
    }

    @Test
    void unContactoMalEscritoSeRechaza() throws Exception {
        guardar("no-es-correo", null, null, false).andExpect(status().isBadRequest());
        guardar(null, "+505 5555 0100", null, false).andExpect(status().isBadRequest());
        guardar(null, "", null, false).andExpect(status().isOk());
    }

    @Test
    void unaSesionVencidaODeUnSuspendidoNoDejaSinPlanesLaPortada() throws Exception {
        String suspendido = crearCuenta(gimnasioSuspendidoPorPago(), "ROLE_ADMIN").token().replace("Bearer ", "");
        for (String sesion : new String[]{"vencida", suspendido}) {
            mvc.perform(get("/api/producto").cookie(new Cookie("saasgym_sesion", sesion))).andExpect(status().isOk());
        }
    }

    @Test
    void soloLaPlataformaLaEdita() throws Exception {
        String admin = crearCuenta(crearGimnasio(), "ROLE_ADMIN").token();
        pedir(get("/api/plataforma/producto"), admin).andExpect(status().isForbidden());
        pedir(put("/api/plataforma/producto").content("{\"politicaPublicada\":false}"), admin).andExpect(status().isForbidden());
        mvc.perform(put("/api/plataforma/producto").contentType("application/json").content("{\"politicaPublicada\":false}"))
                .andExpect(status().is4xxClientError());
    }

    // --- Ayudas ---

    private JsonNode publico() throws Exception {
        return json(mvc.perform(get("/api/producto")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public")));
    }

    private String plan(String precio, String moneda, boolean publico, boolean activo) throws Exception {
        return json(pedir(post("/api/plataforma/planes").content("""
                {"nombre":"Plan %s","precio":%s,"moneda":"%s","modulos":["TIENDA"],"activo":%s,"publico":%s}
                """.formatted(UUID.randomUUID(), precio, moneda, activo, publico)), plataforma.token())
                .andExpect(status().isCreated())).get("id").asString();
    }

    private void promocion(String nombre, String tipo, String valor, String moneda, String mas) throws Exception {
        String cuerpo = "{\"nombre\":\"%s\",\"tipo\":\"%s\",\"valor\":%s,\"moneda\":%s,\"activa\":true%s%s}"
                .formatted(nombre, tipo, valor, moneda, mas, mas.contains("publica") ? "" : ",\"publica\":true");
        pedir(post("/api/plataforma/promociones").content(cuerpo), plataforma.token()).andExpect(status().isCreated());
    }

    private ResultActions guardar(String correo, String whatsapp, String politica, boolean publicada) throws Exception {
        return pedir(put("/api/plataforma/producto").content("""
                {"correo":%s,"whatsapp":%s,"politicaReembolso":%s,"politicaPublicada":%s}
                """.formatted(texto(correo), texto(whatsapp), texto(politica), publicada)), plataforma.token());
    }

    private static String texto(String valor) {
        return valor == null ? "null" : "\"" + valor + "\"";
    }
}
