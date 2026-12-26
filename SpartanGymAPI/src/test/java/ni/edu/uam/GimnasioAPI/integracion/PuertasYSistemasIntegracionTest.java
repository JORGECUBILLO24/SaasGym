package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.DibujoQrTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * La puerta enseña el QR del gimnasio y abre cuando un socio lo escanea con su app. Ella y los otros sistemas
 * entran con una clave, no con una cuenta.
 */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class PuertasYSistemasIntegracionTest extends GimnasioDePruebaBase {

    private String puerta;

    @BeforeEach
    void ponerPuerta() throws Exception {
        puerta = clave("PUERTA", centro, false, admin);
    }

    @Test
    void abreCuandoElSocioEscaneaSuQrConLaApp() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        Qr qr = mostrar(puerta);
        assertThat(mirar(puerta, qr).get("estado").asString()).isEqualTo("ESPERANDO");

        assertThat(json(escanear(qr, cuentaSocio).andExpect(status().isOk())).get("estado").asString()).isEqualTo("Permitido");

        JsonNode r = mirar(puerta, qr);
        assertThat(r.get("estado").asString()).isEqualTo("USADO");
        assertThat(r.get("qr").asString()).isEqualTo(qr.sesion());
        assertThat(r.get("abrir").asBoolean()).isTrue();
        assertThat(r.get("socio").asString()).isEqualTo("Ana");
        assertThat(entradas("Permitido")).isEqualTo(1);
    }

    @Test
    void sinMembresiaNoAbreYQuedaElIntento() throws Exception {
        Qr qr = mostrar(puerta);
        escanear(qr, cuentaSocio).andExpect(status().isOk());
        JsonNode r = mirar(puerta, qr);
        assertThat(r.get("estado").asString()).isEqualTo("USADO");
        assertThat(r.get("abrir").asBoolean()).isFalse();
        assertThat(entradas("Sin membresia")).isEqualTo(1);
    }

    @Test
    void laPuertaSeEnteraEnCuantoLoEscanean() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        Qr qr = mostrar(puerta);
        long inicio = System.nanoTime();
        CompletableFuture<JsonNode> esperando = CompletableFuture.supplyAsync(() -> sinFallar(() -> mirar(puerta, 20, qr)));
        Thread.sleep(700);
        assertThat(esperando).isNotDone();
        escanear(qr, cuentaSocio).andExpect(status().isOk());
        assertThat(esperando.get(10, TimeUnit.SECONDS).get("abrir").asBoolean()).isTrue();
        assertThat(Duration.ofNanos(System.nanoTime() - inicio)).isLessThan(Duration.ofSeconds(10));
    }

    @Test
    void siNadieLoEscaneaDejaDeEsperar() throws Exception {
        assertThat(mirar(puerta, 1, mostrar(puerta)).get("estado").asString()).isEqualTo("ESPERANDO");
    }

    @Test
    void unQrDejaPasarAUnaSolaPersona() throws Exception {
        List<Cuenta> varios = IntStream.range(0, 5).mapToObj(i -> socio(gimnasio, centro, "Socio" + i)).toList();
        for (Cuenta uno : varios) {
            cobrar(uno.id(), mensual, "Efectivo", recepcion);
        }
        Qr qr = mostrar(puerta);
        List<CompletableFuture<Integer>> intentos = varios.stream().map(quien -> CompletableFuture.supplyAsync(
                () -> sinFallar(() -> escanear(qr, quien).andReturn().getResponse().getStatus()))).toList();
        assertThat(intentos.stream().map(CompletableFuture::join)).containsOnly(200, 409).containsOnlyOnce(200);
        assertThat(mirar(puerta, qr).get("abrir").asBoolean()).isTrue();

        String error = escanear(qr, cuentaSocio).andExpect(status().isConflict()).andReturn().getResponse().getContentAsString();
        assertThat(error).contains("Escanea el que aparece ahora en la pantalla");
    }

    /** Dos personas pueden escanear el mismo QR en el mismo instante, una de ellas sin membresía. */
    @Test
    void siLoEscaneanDosALaVezAbrePorQuienPuedePasar() throws Exception {
        UUID intento = jdbc.queryForObject("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora, estado_acceso) "
                + "VALUES (?, ?, now(), 'Sin membresia') RETURNING id", UUID.class, gimnasio, socio(gimnasio, centro, "Beto").id());
        cobrar(socio, mensual, "Efectivo", recepcion);
        Qr qr = mostrar(puerta);
        escanear(qr, cuentaSocio).andExpect(status().isOk());
        jdbc.update("INSERT INTO asistencia_reingresos (qr_token_hash, gimnasio_id, asistencia_id, ocurrido_en) "
                + "SELECT qr_token_hash, gimnasio_id, ?, now() FROM asistencias WHERE socio_id = ?", intento, socio);
        JsonNode r = mirar(puerta, qr);
        assertThat(r.get("abrir").asBoolean()).isTrue();
        assertThat(r.get("socio").asString()).isEqualTo("Ana");
    }

    @Test
    void volverElMismoDiaAbreSinContarOtraAsistencia() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        for (int vez = 0; vez < 3; vez++) {
            Qr qr = mostrar(puerta);
            escanear(qr, cuentaSocio).andExpect(status().isOk());
            assertThat(mirar(puerta, qr).get("abrir").asBoolean()).isTrue();
        }
        assertThat(entradas("Permitido")).isEqualTo(1);
    }

    /** El teléfono puede tardar: se mira también el QR que la pantalla acaba de cambiar. */
    @Test
    void seMiranVariosQrALaVez() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        Qr anterior = mostrar(puerta);
        Qr nuevo = mostrar(puerta);
        escanear(anterior, cuentaSocio).andExpect(status().isOk());
        JsonNode r = mirar(puerta, anterior, nuevo);
        assertThat(r.get("qr").asString()).isEqualTo(anterior.sesion());
        assertThat(r.get("abrir").asBoolean()).isTrue();
        assertThat(mirar(puerta, nuevo).get("estado").asString()).isEqualTo("ESPERANDO");
    }

    @Test
    void cadaPuertaAbreASuSucursalSalvoQueSeaDeTodas() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        String delNorte = clave("PUERTA", norte, false, admin);
        Qr qr = mostrar(delNorte);
        String error = escanear(qr, cuentaSocio).andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertThat(error).contains("Tu membresía es de Centro");
        assertThat(entradas("Permitido")).isZero();
        assertThat(mirar(delNorte, qr).get("estado").asString()).isEqualTo("ESPERANDO");

        // Ese intento no gasta el QR: el siguiente sí pasa.
        escanear(qr, socio(gimnasio, norte, "Beto")).andExpect(status().isOk());
        assertThat(mirar(delNorte, qr).get("socio").asString()).isEqualTo("Beto");

        String deTodas = clave("PUERTA", norte, true, admin);
        Qr otro = mostrar(deTodas);
        escanear(otro, cuentaSocio).andExpect(status().isOk());
        assertThat(mirar(deTodas, otro).get("abrir").asBoolean()).isTrue();
    }

    @Test
    void elQrDeUnGimnasioNoSirveEnOtro() throws Exception {
        UUID otro = crearGimnasio();
        Cuenta ajeno = crearCuenta(otro, "ROLE_ADMIN");
        String suya = clave("PUERTA", sucursal(otro, "Única"), true, ajeno);
        cobrar(socio, mensual, "Efectivo", recepcion);

        Qr qrAjeno = mostrar(suya);
        String error = escanear(qrAjeno, cuentaSocio).andExpect(status().isBadRequest()).andReturn().getResponse().getContentAsString();
        assertThat(error).contains("QR inválido para este gimnasio.");
        assertThat(mirar(suya, qrAjeno).get("estado").asString()).isEqualTo("ESPERANDO");
        assertThat(entradas("Permitido")).isZero();

        Qr mio = mostrar(puerta);
        escanear(mio, cuentaSocio).andExpect(status().isOk());
        assertThat(mirar(suya, mio).toString()).contains("VENCIDO").doesNotContain("Ana");

        assertThat(leer("/api/claves", ajeno)).hasSize(1);
        String id = leer("/api/claves", admin).get(0).get("id").asString();
        pedir(delete("/api/claves/" + id), ajeno.token()).andExpect(status().isNotFound());
        mandar("/api/claves", "{\"tipo\":\"PUERTA\",\"nombre\":\"Robada\",\"sucursalId\":\"" + centro + "\"}", ajeno).andExpect(status().isBadRequest());
    }

    @Test
    void loDeUnaPuertaSoloLoVeElla() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        Qr qr = mostrar(puerta);
        escanear(qr, cuentaSocio).andExpect(status().isOk());
        assertThat(mirar(clave("PUERTA", centro, false, admin), qr).get("estado").asString()).isEqualTo("VENCIDO");
        pedir(get("/api/asistencias/estado/" + qr.sesion()), recepcion.token()).andExpect(status().isForbidden());

        // Y ella no se entera de lo que se escanea en recepción.
        JsonNode deRecepcion = leer("/api/asistencias/qr-validacion", recepcion);
        escanear(new Qr("", deRecepcion.get("token").asString()), cuentaSocio).andExpect(status().isOk());
        assertThat(mirar(puerta, new Qr(deRecepcion.get("sessionId").asString(), "")).get("estado").asString()).isEqualTo("VENCIDO");
    }

    /** Pasa si la API se reinicia: la puerta pide otro en vez de dejar en pantalla uno que ya no sirve. */
    @Test
    void siElQrYaNoExisteLoDice() throws Exception {
        assertThat(mirar(puerta, new Qr(UUID.randomUUID().toString(), "")).get("estado").asString()).isEqualTo("VENCIDO");
        conClave(get("/api/puerta/entrada"), puerta).andExpect(status().isBadRequest());
    }

    @Test
    void alQuitarLaClaveSuQrDejaDeServir() throws Exception {
        cobrar(socio, mensual, "Efectivo", recepcion);
        Qr qr = mostrar(puerta);
        pedir(delete("/api/claves/" + leer("/api/claves", admin).get(0).get("id").asString()), admin.token()).andExpect(status().isNoContent());
        escanear(qr, cuentaSocio).andExpect(status().isBadRequest());
        assertThat(entradas("Permitido")).isZero();
    }

    @Test
    void laPantallaSabeDeQuienEs() throws Exception {
        JsonNode r = json(conClave(get("/api/puerta/estado"), puerta).andExpect(status().isOk()));
        assertThat(r.get("puerta").asString()).isEqualTo("Entrada");
        assertThat(r.get("gimnasio").asString()).isEqualTo(jdbc.queryForObject("SELECT nombre_comercial FROM gimnasios WHERE id = ?", String.class, gimnasio));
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
        escanear(mostrar(puerta), cuentaSocio).andExpect(status().isOk());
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

    private record Qr(String sesion, String token) {
    }

    /** Lo que la puerta pone en su pantalla. El código sale del dibujo, como lo leería la cámara del socio. */
    private Qr mostrar(String clave) throws Exception {
        JsonNode r = json(conClave(post("/api/puerta/qr"), clave).andExpect(status().isOk()));
        assertThat(r.get("segundos").asInt()).isBetween(30, 90);
        return new Qr(r.get("sesion").asString(), DibujoQrTest.leer(r.get("imagen").asString()));
    }

    /** Lo que hace la app del socio al apuntar la cámara. */
    private ResultActions escanear(Qr qr, Cuenta quien) throws Exception {
        return pedir(post("/api/asistencias/check-in-qr-web").content("{\"token\":\"" + qr.token() + "\"}"), quien.token());
    }

    private JsonNode mirar(String clave, Qr... qrs) throws Exception {
        return mirar(clave, 0, qrs);
    }

    private JsonNode mirar(String clave, int segundos, Qr... qrs) throws Exception {
        MockHttpServletRequestBuilder pedido = get("/api/puerta/entrada").param("espera", String.valueOf(segundos));
        for (Qr qr : qrs) {
            pedido.param("qr", qr.sesion());
        }
        return json(conClave(pedido, clave).andExpect(status().isOk()));
    }

    private static <T> T sinFallar(Callable<T> tarea) {
        try {
            return tarea.call();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private int entradas(String estado) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM asistencias WHERE socio_id = ? AND estado_acceso = ?", Integer.class, socio, estado);
    }
}
