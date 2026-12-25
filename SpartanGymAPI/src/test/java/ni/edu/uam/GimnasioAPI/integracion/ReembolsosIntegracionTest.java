package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Devolver dinero de un pago que sí se hizo: queda anotado, nunca pasa de lo pagado y quita solo los meses que se pidan. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class ReembolsosIntegracionTest extends SuscripcionesPostgresBase {

    @Test
    void devolverPartesQuitaLosMesesPedidosYDejaElPago() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);
        String pago = pagoDe(gimnasio, "30", 3);
        assertThat(vence(gimnasio)).isEqualTo(HOY.plusMonths(3));

        reembolsar(gimnasio, pago, UUID.randomUUID(), "20", 2).andExpect(status().isOk())
                .andExpect(jsonPath("$.suscripcion.proximoCobro").value(HOY.plusMonths(1).toString()))
                .andExpect(jsonPath("$.pago.monto").value(30.0))
                .andExpect(jsonPath("$.pago.anulado").value(false))
                .andExpect(jsonPath("$.pago.reembolsos[0].monto").value(20.0))
                .andExpect(jsonPath("$.pago.reembolsos[0].registradoPor").value(plataforma.correo()));
        // Un gesto comercial: dinero sí, días no.
        reembolsar(gimnasio, pago, UUID.randomUUID(), "5", 0).andExpect(status().isOk());
        assertThat(vence(gimnasio)).isEqualTo(HOY.plusMonths(1));

        assertThat(json(reembolsar(gimnasio, pago, UUID.randomUUID(), "5.01", 0).andExpect(status().isBadRequest())).get("detail").asString())
                .isEqualTo("De ese pago quedan 5.00 USD por devolver.");
        reembolsar(gimnasio, pago, UUID.randomUUID(), "1", 2).andExpect(status().isBadRequest());
        assertThat(detalle(gimnasio).get("historial").toString())
                .contains("REEMBOLSO_REGISTRADO", "20.00 USD, Transferencia, del pago del 10/03/2027. Se le quitan 2 meses. Motivo: Lo pidió a tiempo.");
    }

    @Test
    void devolverloTodoNoLoDejaSinCobro() throws Exception {
        UUID gimnasio = crearGimnasio();
        String pago = pagoDe(gimnasio, "30", 1);

        reembolsar(gimnasio, pago, UUID.randomUUID(), "30", 1).andExpect(status().isOk())
                .andExpect(jsonPath("$.suscripcion.modalidad").value("COBRO"))
                .andExpect(jsonPath("$.suscripcion.proximoCobro").value(HOY.toString()));
        es(HOY.plusDays(4));
        assertThat(estado(gimnasio)).isEqualTo("SUSPENDIDO_POR_PAGO");
    }

    @Test
    void siDejaSuspendidoPideConfirmarloYNoGuardaNada() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);
        String pago = pagoDe(gimnasio, "30", 1);
        es(HOY.plusDays(10));

        reembolsar(gimnasio, pago, UUID.randomUUID(), "30", 1).andExpect(status().isConflict())
                .andExpect(jsonPath("$.codigo").value("CONFIRMAR_SUSPENSION"));
        assertThat(reembolsos(gimnasio)).isEmpty();

        pedir(post(ruta(gimnasio, "/suscripcion/pagos/" + pago + "/reembolsos"))
                .content(cuerpo(UUID.randomUUID(), HOY, "30", 1, true)), plataforma.token()).andExpect(status().isOk())
                .andExpect(jsonPath("$.suscripcion.estado").value("SUSPENDIDO_POR_PAGO"));
    }

    @Test
    void anularloDevuelveLosMesesYDejaVolverAReembolsar() throws Exception {
        UUID gimnasio = crearGimnasio();
        conCobroHasta(gimnasio, HOY);
        String pago = pagoDe(gimnasio, "30", 3);
        String reembolso = json(reembolsar(gimnasio, pago, UUID.randomUUID(), "30", 3)).get("pago").get("reembolsos").get(0).get("id").asString();
        assertThat(vence(gimnasio)).isEqualTo(HOY);
        // Con un reembolso, el pago no se anula: se perdería el rastro del dinero.
        anular(gimnasio, pago, true).andExpect(status().isConflict());

        anularReembolso(gimnasio, pago, reembolso).andExpect(status().isOk())
                .andExpect(jsonPath("$.pago.reembolsos[0].anuladoMotivo").value("Se anotó mal"));
        anularReembolso(gimnasio, pago, reembolso).andExpect(status().isOk());
        assertThat(vence(gimnasio)).isEqualTo(HOY.plusMonths(3));
        assertThat(detalle(gimnasio).get("historial").toString().split("REEMBOLSO_ANULADO")).hasSize(2);

        reembolsar(gimnasio, pago, UUID.randomUUID(), "10", 1).andExpect(status().isOk());
        assertThat(vence(gimnasio)).isEqualTo(HOY.plusMonths(2));
    }

    @Test
    void elDobleClicLoAnotaUnaVezYLaClaveNoSirveParaOtraCosa() throws Exception {
        UUID gimnasio = crearGimnasio();
        String pago = pagoDe(gimnasio, "30", 3);
        UUID clave = UUID.randomUUID();
        reembolsar(gimnasio, pago, clave, "10", 1).andExpect(status().isOk());
        reembolsar(gimnasio, pago, clave, "10", 1).andExpect(status().isOk());
        assertThat(reembolsos(gimnasio)).hasSize(1);
        reembolsar(gimnasio, pago, clave, "11", 1).andExpect(status().isConflict());
        reembolsar(gimnasio, pagoDe(gimnasio, "30", 3), clave, "10", 1).andExpect(status().isConflict());
    }

    @Test
    void variosALaVezNuncaDevuelvenMasDeLoPagado() throws Exception {
        UUID gimnasio = crearGimnasio();
        String pago = pagoDe(gimnasio, "30", 3);
        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(6);
        try {
            List<Future<Integer>> respuestas = IntStream.range(0, 6).mapToObj(i -> hilos.submit(() -> {
                salida.await();
                return reembolsar(gimnasio, pago, UUID.randomUUID(), "10", 0).andReturn().getResponse().getStatus();
            })).toList();
            salida.countDown();
            int hechos = 0;
            for (Future<Integer> respuesta : respuestas) {
                hechos += respuesta.get(30, TimeUnit.SECONDS) == 200 ? 1 : 0;
            }
            assertThat(hechos).isEqualTo(3);
        } finally {
            hilos.shutdownNow();
        }
        assertThat(reembolsos(gimnasio)).hasSize(3);
    }

    @Test
    void unoSoloSeHaceDesdeSuGimnasioYConDatosBuenos() throws Exception {
        UUID gimnasio = crearGimnasio();
        UUID otro = crearGimnasio();
        String pago = pagoDe(gimnasio, "30", 3);
        pagoDe(otro, "30", 3);

        reembolsar(otro, pago, UUID.randomUUID(), "10", 1).andExpect(status().isNotFound());
        pedir(post(ruta(gimnasio, "/suscripcion/pagos/" + pago + "/reembolsos"))
                .content(cuerpo(UUID.randomUUID(), HOY, "10", 1, false)), crearCuenta(gimnasio, "ROLE_ADMIN").token()).andExpect(status().isForbidden());
        for (String malo : List.of(cuerpo(UUID.randomUUID(), HOY.minusDays(1), "10", 1, false), cuerpo(UUID.randomUUID(), HOY.plusDays(1), "10", 1, false),
                cuerpo(UUID.randomUUID(), HOY, "0", 1, false), cuerpo(UUID.randomUUID(), HOY, "10", -1, false),
                cuerpo(UUID.randomUUID(), HOY, "10", 1, false).replace("Lo pidió a tiempo", " "))) {
            pedir(post(ruta(gimnasio, "/suscripcion/pagos/" + pago + "/reembolsos")).content(malo), plataforma.token()).andExpect(status().isBadRequest());
        }
        assertThat(reembolsos(gimnasio)).isEmpty();

        String reembolso = json(reembolsar(gimnasio, pago, UUID.randomUUID(), "10", 1)).get("pago").get("reembolsos").get(0).get("id").asString();
        anularReembolso(otro, pago, reembolso).andExpect(status().isNotFound());
        assertThat(vence(otro)).isEqualTo(HOY.plusMonths(3));
        assertThat(reembolsos(otro)).isEmpty();
    }

    @Test
    void unPagoAnuladoNoSeReembolsa() throws Exception {
        UUID gimnasio = crearGimnasio();
        String pago = pagoDe(gimnasio, "30", 1);
        anular(gimnasio, pago, true).andExpect(status().isOk());
        reembolsar(gimnasio, pago, UUID.randomUUID(), "10", 0).andExpect(status().isConflict());
    }

    // --- Ayudas ---

    private String pagoDe(UUID gimnasio, String monto, int meses) throws Exception {
        precio(gimnasio, "10", "USD", "[]").andExpect(status().isOk());
        return json(pagar(gimnasio, pagoJson(UUID.randomUUID(), HOY, monto, meses)).andExpect(status().isCreated())).get("pago").get("id").asString();
    }

    private static String cuerpo(UUID clave, LocalDate fecha, String monto, int meses, boolean confirmar) {
        return """
                {"clave":"%s","fecha":"%s","monto":%s,"metodo":"Transferencia","motivo":"Lo pidió a tiempo","meses":%d,"confirmarSuspension":%s}
                """.formatted(clave, fecha, monto, meses, confirmar);
    }

    private ResultActions reembolsar(UUID gimnasio, String pago, UUID clave, String monto, int meses) throws Exception {
        return pedir(post(ruta(gimnasio, "/suscripcion/pagos/" + pago + "/reembolsos")).content(cuerpo(clave, HOY, monto, meses, false)),
                plataforma.token());
    }

    private ResultActions anularReembolso(UUID gimnasio, String pago, String reembolso) throws Exception {
        return pedir(post(ruta(gimnasio, "/suscripcion/pagos/" + pago + "/reembolsos/" + reembolso + "/anular"))
                .content("{\"motivo\":\"Se anotó mal\"}"), plataforma.token());
    }

    private JsonNode reembolsos(UUID gimnasio) throws Exception {
        return detalle(gimnasio).get("pagos").get(0).get("reembolsos");
    }
}
