package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** La puerta que abre con el código del socio y los otros sistemas del gimnasio: entran con una clave, no con una cuenta. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class PuertasYSistemasIntegracionTest extends GimnasioDePruebaBase {

    private String puerta;

    @BeforeEach
    void ponerPuerta() throws Exception {
        puerta = clave("PUERTA", centro, false, admin);
    }

    @Test
    void abreAQuienTieneMembresiaYQuedaSuEntrada() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        JsonNode r = pasar(codigo(cuentaSocio), puerta);
        assertThat(r.get("abrir").asBoolean()).isTrue();
        assertThat(r.get("mensaje").asString()).isEqualTo("Bienvenido, Ana.");
        assertThat(entradas("Permitido")).isEqualTo(1);
    }

    @Test
    void noAbreSinMembresiaNiConCodigosMalosOUsados() throws Exception {
        String vencido = codigo(cuentaSocio);
        assertThat(pasar(vencido, puerta).get("abrir").asBoolean()).isFalse();
        assertThat(entradas("Sin membresia")).isEqualTo(1);

        cobrar(socio, mensual, "Efectivo", recepcion);
        String bueno = codigo(cuentaSocio);
        assertThat(pasar(bueno, puerta).get("abrir").asBoolean()).isTrue();
        assertThat(pasar(bueno, puerta).get("abrir").asBoolean()).isFalse();
        for (String malo : List.of("", "cualquier cosa", bueno + "x")) {
            assertThat(pasar(malo, puerta).get("abrir").asBoolean()).isFalse();
        }
    }

    @Test
    void elMismoCodigoEnDosLectoresALaVezAbreUnaSola() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        String codigo = codigo(cuentaSocio);
        List<CompletableFuture<Boolean>> intentos = IntStream.range(0, 6).mapToObj(i -> CompletableFuture.supplyAsync(() -> {
            try {
                return pasar(codigo, puerta).get("abrir").asBoolean();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        })).toList();
        assertThat(intentos.stream().map(CompletableFuture::join).filter(abrio -> abrio).count()).isEqualTo(1);
    }

    @Test
    void cadaPuertaAbreASuSucursalSalvoQueSeaDeTodas() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        assertThat(pasar(codigo(cuentaSocio), clave("PUERTA", norte, false, admin)).get("estado").asString()).isEqualTo("Otra sucursal");
        assertThat(pasar(codigo(cuentaSocio), clave("PUERTA", norte, true, admin)).get("abrir").asBoolean()).isTrue();
    }

    @Test
    void laPuertaDeUnGimnasioNoAbreConCodigosDeOtro() throws Exception {
        UUID otro = crearGimnasio();
        Cuenta ajeno = crearCuenta(otro, "ROLE_ADMIN");
        String suya = clave("PUERTA", sucursal(otro, "Única"), true, ajeno);
        cobrar(socio, mensual, "Efectivo", recepcion);
        JsonNode r = pasar(codigo(cuentaSocio), suya);
        assertThat(r.get("abrir").asBoolean()).isFalse();
        assertThat(r.toString()).doesNotContain("Ana");
        assertThat(entradas("Permitido")).isZero();

        assertThat(leer("/api/claves", ajeno)).hasSize(1);
        String id = leer("/api/claves", admin).get(0).get("id").asString();
        pedir(delete("/api/claves/" + id), ajeno.token()).andExpect(status().isNotFound());
        mandar("/api/claves", "{\"tipo\":\"PUERTA\",\"nombre\":\"Robada\",\"sucursalId\":\"" + centro + "\"}", ajeno).andExpect(status().isBadRequest());
    }

    @Test
    void laClaveSoloSirveParaLoSuyo() throws Exception {
        String sistema = clave("SISTEMA", null, false, admin);
        conClave(get("/api/puerta/estado"), puerta).andExpect(status().isOk());
        conClave(get("/api/v1/socios"), puerta).andExpect(status().isUnauthorized());
        conClave(get("/api/puerta/estado"), sistema).andExpect(status().isUnauthorized());
        conClave(get("/api/socios"), sistema).andExpect(status().is4xxClientError());
        conClave(get("/api/v1/socios"), "sis_inventada").andExpect(status().isUnauthorized());
        // Una cuenta del gimnasio tampoco entra por aquí.
        pedir(get("/api/v1/socios"), admin.token()).andExpect(status().isUnauthorized());
        pedir(get("/api/claves"), recepcion.token()).andExpect(status().isForbidden());

        assertThat(leer("/api/claves", admin).toString()).doesNotContain(puerta).doesNotContain(sistema);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM claves_acceso WHERE huella IN (?, ?)", Integer.class, puerta, sistema)).isZero();
    }

    @Test
    void unaClaveQuitadaOUnGimnasioSuspendidoYaNoEntran() throws Exception {
        String id = leer("/api/claves", admin).get(0).get("id").asString();
        assertThat(leer("/api/claves", admin).get(0).get("usadaEn").isNull()).isTrue();
        conClave(get("/api/puerta/estado"), puerta).andExpect(status().isOk());
        assertThat(leer("/api/claves", admin).get(0).get("usadaEn").isNull()).isFalse();
        pedir(delete("/api/claves/" + id), admin.token()).andExpect(status().isNoContent());
        conClave(get("/api/puerta/estado"), puerta).andExpect(status().isUnauthorized());

        String otra = clave("PUERTA", centro, false, admin);
        jdbc.update("UPDATE gimnasios SET activo = FALSE WHERE id = ?", gimnasio);
        conClave(get("/api/puerta/estado"), otra).andExpect(status().isForbidden());
    }

    @Test
    void otroSistemaLeeLoDeSuGimnasioYNadaMas() throws Exception {
        String pago = cobrar(socio, mensual, "Efectivo", recepcion);
        vender(agua, 2, "Tarjeta", recepcion);
        anular("/api/pagos/" + pago, "Error de caja", admin).andExpect(status().isOk());
        cobrar(socio, mensual, "Tarjeta", recepcion);
        pasar(codigo(cuentaSocio), puerta);
        UUID otro = crearGimnasio();
        String ajena = clave("SISTEMA", null, false, crearCuenta(otro, "ROLE_ADMIN"));
        String mia = clave("SISTEMA", null, false, admin);
        String tramo = "?desde=" + java.time.LocalDate.now().minusDays(2) + "&hasta=" + java.time.LocalDate.now().plusDays(1);

        JsonNode socios = json(conClave(get("/api/v1/socios"), mia).andExpect(status().isOk()));
        assertThat(socios.get("datos")).hasSize(1);
        assertThat(socios.get("datos").get(0).get("puedeEntrar").asBoolean()).isTrue();
        assertThat(socios.get("datos").get(0).get("plan").asString()).isEqualTo("Mensual");
        assertThat(socios.get("hayMas").asBoolean()).isFalse();
        JsonNode cobros = json(conClave(get("/api/v1/cobros" + tramo), mia).andExpect(status().isOk())).get("datos");
        assertThat(cobros).hasSize(3);
        assertThat(cobros.valueStream().filter(c -> c.get("anulado").asBoolean()).count()).isEqualTo(1);
        assertThat(json(conClave(get("/api/v1/entradas" + tramo), mia)).get("datos")).hasSize(1);

        for (String ruta : List.of("/socios", "/cobros" + tramo, "/entradas" + tramo)) {
            assertThat(json(conClave(get("/api/v1" + ruta), ajena).andExpect(status().isOk())).get("datos")).isEmpty();
        }
        conClave(get("/api/v1/cobros?desde=2020-01-01&hasta=2026-01-01"), mia).andExpect(status().isBadRequest());
        conClave(get("/api/v1/cobros"), mia).andExpect(status().isBadRequest());
        conClave(get("/api/v1/socios?pagina=0"), mia).andExpect(status().isBadRequest());
    }

    private String clave(String tipo, UUID sucursal, boolean todas, Cuenta quien) throws Exception {
        String donde = sucursal == null ? "null" : "\"" + sucursal + "\"";
        return json(mandar("/api/claves", "{\"tipo\":\"%s\",\"nombre\":\"Entrada\",\"sucursalId\":%s,\"todasLasSucursales\":%s}".formatted(tipo, donde, todas), quien)
                .andExpect(status().isCreated())).get("clave").asString();
    }

    private ResultActions conClave(MockHttpServletRequestBuilder pedido, String clave) throws Exception {
        return mvc.perform(pedido.header("X-Clave", clave).contentType(MediaType.APPLICATION_JSON));
    }

    private JsonNode pasar(String codigo, String clave) throws Exception {
        return json(conClave(post("/api/puerta/entrada").content("{\"token\":\"" + codigo + "\"}"), clave).andExpect(status().isOk()));
    }

    private String codigo(Cuenta quien) throws Exception {
        return leer("/api/asistencias/qr-activo", quien).get("token").asString();
    }

    private int entradas(String estado) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM asistencias WHERE socio_id = ? AND estado_acceso = ?", Integer.class, socio, estado);
    }
}
