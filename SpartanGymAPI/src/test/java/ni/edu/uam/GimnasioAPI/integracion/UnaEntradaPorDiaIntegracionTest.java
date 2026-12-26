package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.DibujoQrTest;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Entrar, salir y volver el mismo día es un solo día: no se cobra ni se cuenta dos veces. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class UnaEntradaPorDiaIntegracionTest extends SuscripcionesPostgresBase {

    private static final LocalDate LUNES = LocalDate.of(2027, 3, 8);
    private static final LocalDate VENCE = LUNES.plusDays(20);

    private UUID gimnasio;
    private Cuenta admin;
    private Cuenta recepcion;
    private Cuenta socio;

    @BeforeEach
    void preparar() {
        es(LUNES.atTime(14, 0));
        gimnasio = crearGimnasio();
        admin = crearCuenta(gimnasio, "ROLE_ADMIN");
        recepcion = crearCuenta(gimnasio, "ROLE_RECEPCIONISTA");
        socio = socioCon(VENCE);
    }

    @Test
    void entrarALas2YEscanearOtraVezALas5EsUnSoloLunes() throws Exception {
        JsonNode primera = escanearEnRecepcion();
        assertThat(primera.get("reingreso").asBoolean()).isFalse();

        es(LUNES.atTime(17, 0));
        JsonNode segunda = escanearEnRecepcion();
        assertThat(segunda.get("estado").asString()).isEqualTo("Permitido");
        assertThat(segunda.get("reingreso").asBoolean()).isTrue();
        assertThat(segunda.get("mensaje").asString()).isEqualTo("Ya había entrado hoy a las 2:00 PM. Puede volver a pasar.");
        assertThat(segunda.get("id").asString()).isEqualTo(primera.get("id").asString());

        assertThat(entradas()).isEqualTo(1);
        assertThat(json(pedir(get("/api/asistencias/socio/" + socio.id()), socio.token())).size()).isEqualTo(1);
        assertThat(diasContados()).isEqualTo(1);
        assertThat(json(pedir(get("/api/reportes/resumen"), admin.token())).get("asistenciasRegistradas").asInt()).isEqualTo(1);
    }

    @Test
    void puedeVolverLasVecesQueQuieraSinQueCambieSuMembresiaNiSeLeCobre() throws Exception {
        for (int hora = 6; hora < 22; hora += 2) {
            es(LUNES.atTime(hora, 0));
            assertThat(escanearEnRecepcion().get("estado").asString()).isEqualTo("Permitido");
        }
        assertThat(entradas()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT fecha_vencimiento FROM membresias_socio WHERE socio_id = ?", LocalDate.class, socio.id()))
                .isEqualTo(VENCE);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pagos WHERE gimnasio_id = ?", Integer.class, gimnasio)).isEqualTo(1);
    }

    @Test
    void elDiaSiguienteEsOtraEntrada() throws Exception {
        es(LUNES.atTime(23, 50));
        escanearEnRecepcion();
        es(LUNES.plusDays(1).atTime(0, 5));
        assertThat(escanearEnRecepcion().get("reingreso").asBoolean()).isFalse();
        assertThat(entradas()).isEqualTo(2);
        assertThat(diasContados()).isEqualTo(2);
    }

    @Test
    void daIgualSiEntraPorLaPuertaPorRecepcionOLoBuscanPorNombre() throws Exception {
        entrarPorLaPuerta();
        escanearEnRecepcion();
        JsonNode porNombre = json(pedir(post("/api/asistencias/check-in").content("{\"idSocio\":\"" + socio.id() + "\"}"), recepcion.token())
                .andExpect(status().isOk()));
        assertThat(porNombre.get("reingreso").asBoolean()).isTrue();
        assertThat(porNombre.get("mensaje").asString()).contains("Puede volver a pasar");
        assertThat(entradas()).isEqualTo(1);
    }

    @Test
    void dosEscaneosALaVezDejanUnaEntrada() throws Exception {
        List<String> codigos = List.of(codigoDeRecepcion(), codigoDeRecepcion(), codigoDeRecepcion(), codigoDeRecepcion());
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(codigos.size());
        try {
            List<Future<Integer>> respuestas = codigos.stream().map(codigo -> hilos.submit(() -> {
                salida.await();
                return usar(codigo, socio);
            })).toList();
            salida.countDown();
            for (Future<Integer> respuesta : respuestas) {
                assertThat(respuesta.get(30, TimeUnit.SECONDS)).isEqualTo(200);
            }
        } finally {
            hilos.shutdownNow();
        }
        assertThat(entradas()).isEqualTo(1);
    }

    @Test
    void elCodigoUsadoParaVolverQuedaGastadoYRecepcionLoVe() throws Exception {
        escanearEnRecepcion();
        String codigo = codigoDeRecepcion();
        assertThat(usar(codigo, socio)).isEqualTo(200);

        JsonNode pantalla = json(pedir(post("/api/asistencias/qr-validacion/estado").content("{\"token\":\"" + codigo + "\"}"), recepcion.token())
                .andExpect(status().isOk()));
        assertThat(pantalla.get("estado").asString()).isEqualTo("Permitido");
        assertThat(pantalla.get("reingreso").asBoolean()).isTrue();

        assertThat(usar(codigo, socio)).isEqualTo(409);
        assertThat(usar(codigo, socioCon(VENCE))).isEqualTo(409);
    }

    @Test
    void siLoSuspendenDespuesDeEntrarYaNoVuelveAPasar() throws Exception {
        escanearEnRecepcion();
        jdbc.update("UPDATE socios SET estado_acceso = 'Suspendido' WHERE usuario_id = ?", socio.id());
        JsonNode intento = escanearEnRecepcion();
        assertThat(intento.get("estado").asString()).isEqualTo("Suspendido");
        assertThat(intento.get("mensaje").asString()).contains("No permitas el ingreso");
        assertThat(diasContados()).isEqualTo(1);
    }

    @Test
    void siRenuevaElMismoDiaSuEntradaCuenta() throws Exception {
        jdbc.update("UPDATE membresias_socio SET fecha_vencimiento = ? WHERE socio_id = ?", LUNES.minusDays(1), socio.id());
        assertThat(escanearEnRecepcion().get("estado").asString()).isEqualTo("Sin membresia");
        assertThat(diasContados()).isZero();

        jdbc.update("UPDATE membresias_socio SET fecha_vencimiento = ? WHERE socio_id = ?", VENCE, socio.id());
        JsonNode renovado = escanearEnRecepcion();
        assertThat(renovado.get("estado").asString()).isEqualTo("Permitido");
        assertThat(renovado.get("reingreso").asBoolean()).isFalse();
        assertThat(diasContados()).isEqualTo(1);
    }

    private Cuenta socioCon(LocalDate vence) {
        Cuenta cuenta = crearCuenta(gimnasio, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, estado_acceso) VALUES (?, ?, 'Socio', 'Prueba', 'Activo')",
                cuenta.id(), gimnasio);
        Integer tipo = jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) VALUES (?, ?, 30, 100) RETURNING id",
                Integer.class, gimnasio, "Mensual " + UUID.randomUUID().toString().substring(0, 8));
        UUID pago = jdbc.queryForObject("INSERT INTO pagos (gimnasio_id, socio_id, monto, metodo_pago) VALUES (?, ?, 100, 'Efectivo') RETURNING id",
                UUID.class, gimnasio, cuenta.id());
        jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, pago_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, ?, ?, 'Activa')", gimnasio, cuenta.id(), tipo, pago, vence.minusDays(30), vence);
        return cuenta;
    }

    private String codigoDeRecepcion() throws Exception {
        return json(pedir(get("/api/asistencias/qr-validacion"), recepcion.token())).get("token").asString();
    }

    private JsonNode escanearEnRecepcion() throws Exception {
        return json(pedir(post("/api/asistencias/check-in-qr-web").content("{\"token\":\"" + codigoDeRecepcion() + "\"}"), socio.token())
                .andExpect(status().isOk()));
    }

    private int usar(String codigo, Cuenta quien) throws Exception {
        return pedir(post("/api/asistencias/check-in-qr-web").content("{\"token\":\"" + codigo + "\"}"), quien.token())
                .andReturn().getResponse().getStatus();
    }

    private void entrarPorLaPuerta() throws Exception {
        UUID sucursal = jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, 'Centro', 'Managua', 50, '06:00', '21:00') RETURNING id", UUID.class, gimnasio);
        String clave = json(pedir(post("/api/claves").content("{\"tipo\":\"PUERTA\",\"nombre\":\"Entrada\",\"sucursalId\":\"" + sucursal + "\"}"),
                admin.token()).andExpect(status().isCreated())).get("clave").asString();
        String dibujo = json(mvc.perform(post("/api/puerta/qr").header("X-Clave", clave)).andExpect(status().isOk())).get("imagen").asString();
        assertThat(usar(DibujoQrTest.leer(dibujo), socio)).isEqualTo(200);
    }

    private int entradas() {
        return jdbc.queryForObject("SELECT count(*) FROM asistencias WHERE socio_id = ?", Integer.class, socio.id());
    }

    /** Los que cuentan para la racha: se enciende al séptimo. */
    private int diasContados() throws Exception {
        assertThat(FechaNegocio.hoy()).isBetween(LUNES, LUNES.plusDays(1));
        return 7 - json(pedir(get("/api/rachas/mia"), socio.token()).andExpect(status().isOk())).get("diasParaEncender").asInt();
    }
}
