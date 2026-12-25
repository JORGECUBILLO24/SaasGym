package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Promociones que se ofrecen y el descuento que lleva cada cliente. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class PromocionesIntegracionTest extends SuscripcionesPostgresBase {

    @Test
    void laPromocionRebajaElTotalPorSusMesesYDespuesVuelveElPrecio() throws Exception {
        UUID gimnasio = conPrecio("30", "USD");
        conCobroHasta(gimnasio, HOY.plusDays(10));
        UUID otro = conPrecio("30", "USD");
        String promocion = crear("PORCENTAJE", "20", "null", "2", "").get("id").asString();

        aplicar(gimnasio, "{\"promocionId\":\"" + promocion + "\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.subtotal").value(40.0))
                .andExpect(jsonPath("$.total").value(32.0))
                .andExpect(jsonPath("$.descuento.monto").value(8.0))
                .andExpect(jsonPath("$.descuento.hasta").value(HOY.plusDays(10).plusMonths(2).toString()));

        // La lista y el resumen suman lo mismo que el detalle.
        assertThat(deLaLista(gimnasio).get("suscripcion").get("total").asDouble()).isEqualTo(32);
        assertThat(suscripcion(otro).get("total").asDouble()).isEqualTo(40);
        assertThat(suscripcion(otro).get("descuento").isNull()).isTrue();
        assertThat(detalle(gimnasio).get("historial").toString()).contains("DESCUENTO_APLICADO", "20 % menos al mes, hasta el 20/05/2027");
        assertThat(buscar(promocion).get("gimnasios").asInt()).isEqualTo(1);

        es(HOY.plusDays(11).plusMonths(2));
        assertThat(suscripcion(gimnasio).get("total").asDouble()).isEqualTo(40);
        assertThat(suscripcion(gimnasio).get("descuento").isNull()).isTrue();
        assertThat(deLaLista(gimnasio).get("suscripcion").get("total").asDouble()).isEqualTo(40);
        assertThat(buscar(promocion).get("gimnasios").asInt()).isZero();
    }

    @Test
    void cambiarOEliminarLaPromocionNoLeCambiaElTratoAQuienYaLaTiene() throws Exception {
        UUID gimnasio = conPrecio("30", "USD");
        String promocion = crear("PORCENTAJE", "50", "null", "null", "").get("id").asString();
        aplicar(gimnasio, "{\"promocionId\":\"" + promocion + "\"}").andExpect(status().isOk());

        pedir(put("/api/plataforma/promociones/" + promocion).content(promocionJson("PORCENTAJE", "10", "null", "1", "")), plataforma.token())
                .andExpect(status().isOk());
        assertThat(suscripcion(gimnasio).get("total").asDouble()).isEqualTo(20);
        pedir(delete("/api/plataforma/promociones/" + promocion), plataforma.token()).andExpect(status().isNoContent());
        assertThat(suscripcion(gimnasio).get("total").asDouble()).isEqualTo(20);
        assertThat(suscripcion(gimnasio).get("descuento").get("promocionId").isNull()).isTrue();
    }

    @Test
    void unDescuentoEspecialEsSoloDeEseClienteYSePuedeQuitar() throws Exception {
        UUID gimnasio = conPrecio("30", "USD");
        String especial = "{\"nombre\":\" Fundador \",\"tipo\":\"MONTO\",\"valor\":12.5}";
        aplicar(gimnasio, especial).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(27.5))
                .andExpect(jsonPath("$.descuento.nombre").value("Fundador"))
                .andExpect(jsonPath("$.descuento.hasta").isEmpty());
        aplicar(gimnasio, especial).andExpect(status().isOk());
        assertThat(detalle(gimnasio).get("historial").toString().split("DESCUENTO_APLICADO")).hasSize(2);

        pedir(delete(ruta(gimnasio, "/suscripcion/descuento")), plataforma.token()).andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(40.0));
        assertThat(detalle(gimnasio).get("historial").toString()).contains("DESCUENTO_QUITADO");
    }

    @Test
    void unMontoFijoSeQuitaSiCambiaLaMonedaYUnPorcentajeNo() throws Exception {
        UUID gimnasio = conPrecio("30", "USD");
        aplicar(gimnasio, "{\"nombre\":\"Fijo\",\"tipo\":\"MONTO\",\"valor\":5}").andExpect(status().isOk());
        precio(gimnasio, "1000", "NIO", "[]").andExpect(status().isOk());
        assertThat(suscripcion(gimnasio).get("total").asDouble()).isEqualTo(1000);
        assertThat(detalle(gimnasio).get("historial").toString()).contains("Se quitó porque estaba en USD");

        aplicar(gimnasio, "{\"nombre\":\"Diez\",\"tipo\":\"PORCENTAJE\",\"valor\":10}").andExpect(status().isOk());
        precio(gimnasio, "30", "USD", "[]").andExpect(status().isOk());
        assertThat(suscripcion(gimnasio).get("total").asDouble()).isEqualTo(27);
    }

    @Test
    void soloSeDaLaQueSeOfreceHoyYAQuienLeToca() throws Exception {
        UUID gimnasio = conPrecio("30", "USD");
        String plan = json(pedir(post("/api/plataforma/planes").content("""
                {"nombre":"Plan %s","precio":30,"moneda":"USD","modulos":[],"activo":true}
                """.formatted(UUID.randomUUID())), plataforma.token()).andExpect(status().isCreated())).get("id").asString();
        String terminada = crear("PORCENTAJE", "10", "null", "1", ",\"terminaEl\":\"" + HOY.minusDays(1) + "\"").get("id").asString();
        String futura = crear("PORCENTAJE", "10", "null", "1", ",\"empiezaEl\":\"" + HOY.plusDays(1) + "\"").get("id").asString();
        String enCordobas = crear("MONTO", "10", "\"NIO\"", "1", "").get("id").asString();
        String deUnPlan = crear("PORCENTAJE", "10", "null", "1", ",\"planId\":\"" + plan + "\"").get("id").asString();

        for (String promocion : new String[]{terminada, futura, enCordobas, deUnPlan}) {
            aplicar(gimnasio, "{\"promocionId\":\"" + promocion + "\"}").andExpect(status().isBadRequest());
        }
        pedir(put(ruta(gimnasio, "/suscripcion/plan")).content("{\"planId\":\"" + plan + "\"}"), plataforma.token()).andExpect(status().isOk());
        aplicar(gimnasio, "{\"promocionId\":\"" + deUnPlan + "\"}").andExpect(status().isOk());
        aplicar(gimnasio, "{\"promocionId\":\"" + UUID.randomUUID() + "\"}").andExpect(status().isNotFound());
        aplicar(UUID.randomUUID(), "{\"nombre\":\"X\",\"tipo\":\"MONTO\",\"valor\":5}").andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "{\"nombre\":\"X\"}", "{\"nombre\":\" \",\"tipo\":\"MONTO\",\"valor\":5}",
            "{\"nombre\":\"X\",\"tipo\":\"PORCENTAJE\",\"valor\":100.01}", "{\"nombre\":\"X\",\"tipo\":\"MONTO\",\"valor\":0}",
            "{\"nombre\":\"X\",\"tipo\":\"MONTO\",\"valor\":5,\"meses\":0}", "{\"nombre\":\"X\",\"tipo\":\"REGALO\",\"valor\":5}"})
    void unDescuentoSinSentidoSeRechaza(String cuerpo) throws Exception {
        UUID gimnasio = conPrecio("30", "USD");
        aplicar(gimnasio, cuerpo).andExpect(status().isBadRequest());
        assertThat(suscripcion(gimnasio).get("total").asDouble()).isEqualTo(40);
    }

    @Test
    void unaPromocionMalPuestaSeRechaza() throws Exception {
        rechaza(promocionJson("PORCENTAJE", "101", "null", "1", ""));
        rechaza(promocionJson("PORCENTAJE", "10", "\"USD\"", "1", ""));
        rechaza(promocionJson("MONTO", "10", "null", "1", ""));
        rechaza(promocionJson("PORCENTAJE", "10", "null", "37", ""));
        rechaza(promocionJson("PORCENTAJE", "10", "null", "1",
                ",\"empiezaEl\":\"%s\",\"terminaEl\":\"%s\"".formatted(HOY, HOY.minusDays(1))));
        JsonNode promocion = crear("PORCENTAJE", "10", "null", "1", "");
        pedir(post("/api/plataforma/promociones").content(promocionJson("PORCENTAJE", "10", "null", "1", "")
                .replaceFirst("Promo [^\"]+", promocion.get("nombre").asString().toUpperCase())), plataforma.token())
                .andExpect(status().isConflict());
    }

    @Test
    void soloLaPlataformaManejaPromocionesYDescuentos() throws Exception {
        UUID gimnasio = conPrecio("30", "USD");
        String admin = crearCuenta(gimnasio, "ROLE_ADMIN").token();
        pedir(get("/api/plataforma/promociones"), admin).andExpect(status().isForbidden());
        pedir(post("/api/plataforma/promociones").content(promocionJson("PORCENTAJE", "10", "null", "1", "")), admin).andExpect(status().isForbidden());
        pedir(put(ruta(gimnasio, "/suscripcion/descuento")).content("{\"nombre\":\"X\",\"tipo\":\"PORCENTAJE\",\"valor\":100}"), admin)
                .andExpect(status().isForbidden());
        pedir(delete(ruta(gimnasio, "/suscripcion/descuento")), admin).andExpect(status().isForbidden());
    }

    // --- Ayudas ---

    /** Con un extra de 10, para ver que el descuento va sobre todo. */
    private UUID conPrecio(String base, String moneda) throws Exception {
        UUID gimnasio = crearGimnasio();
        precio(gimnasio, base, moneda, "[{\"nombre\":\"Soporte\",\"monto\":10}]").andExpect(status().isOk());
        return gimnasio;
    }

    private static String promocionJson(String tipo, String valor, String moneda, String meses, String mas) {
        return """
                {"nombre":"Promo %s","tipo":"%s","valor":%s,"moneda":%s,"meses":%s,"publica":false,"activa":true%s}
                """.formatted(UUID.randomUUID(), tipo, valor, moneda, meses, mas);
    }

    private JsonNode crear(String tipo, String valor, String moneda, String meses, String mas) throws Exception {
        return json(pedir(post("/api/plataforma/promociones").content(promocionJson(tipo, valor, moneda, meses, mas)), plataforma.token())
                .andExpect(status().isCreated()));
    }

    private void rechaza(String cuerpo) throws Exception {
        pedir(post("/api/plataforma/promociones").content(cuerpo), plataforma.token()).andExpect(status().isBadRequest());
    }

    private ResultActions aplicar(UUID gimnasio, String cuerpo) throws Exception {
        return pedir(put(ruta(gimnasio, "/suscripcion/descuento")).content(cuerpo), plataforma.token());
    }

    private JsonNode buscar(String promocion) throws Exception {
        for (JsonNode fila : json(pedir(get("/api/plataforma/promociones"), plataforma.token()).andExpect(status().isOk()))) {
            if (promocion.equals(fila.get("id").asString())) {
                return fila;
            }
        }
        throw new AssertionError("La promoción no está en la lista");
    }
}
