package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/** Envíos que llegan a la vez, con hilos y transacciones de verdad. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class ConcurrenciaEntrenamientosIntegracionTest extends EntrenamientosPostgresBase {

    @SafeVarargs
    private List<JsonNode> aLaVez(Callable<JsonNode>... envios) throws Exception {
        CyclicBarrier salida = new CyclicBarrier(envios.length);
        ExecutorService hilos = Executors.newFixedThreadPool(envios.length);
        try {
            List<Future<JsonNode>> futuros = new ArrayList<>();
            for (Callable<JsonNode> envio : envios) {
                futuros.add(hilos.submit(() -> {
                    salida.await(10, TimeUnit.SECONDS);
                    return envio.call();
                }));
            }
            List<JsonNode> respuestas = new ArrayList<>();
            for (Future<JsonNode> futuro : futuros) {
                respuestas.add(futuro.get(60, TimeUnit.SECONDS));
            }
            return respuestas;
        } finally {
            hilos.shutdownNow();
        }
    }

    private List<Map<String, Object>> series(List<UUID> ids) {
        List<Map<String, Object>> series = new ArrayList<>();
        ids.forEach(id -> series.add(serie(id, ejercicios.get(0), series.size() + 1, "40", 10, 1)));
        return series;
    }

    private static <T> List<T> invertida(List<T> lista) {
        List<T> copia = new ArrayList<>(lista);
        Collections.reverse(copia);
        return copia;
    }

    @RepeatedTest(5)
    void dosEnviosIgualesALaVezGuardanUnaSolaVez() throws Exception {
        Cuenta socio = crearSocio(gimnasioA);
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ids.add(UUID.randomUUID());
        }
        Map<String, Object> envio = envio(socio, sesion(UUID.randomUUID(), null, Instant.now(), series(ids)));

        List<JsonNode> respuestas = aLaVez(() -> sincronizar(socio, envio), () -> sincronizar(socio, envio), () -> sincronizar(socio, envio));

        List<String> primeros = respuestas.stream().map(respuesta -> estados(respuesta).get(0)).sorted().toList();
        assertThat(primeros).containsExactly("GUARDADA", "YA_ESTABA", "YA_ESTABA");
        // Cada envío queda entero de un lado: o guardó todo o ya estaba todo.
        respuestas.forEach(respuesta -> assertThat(estados(respuesta)).containsOnly(estados(respuesta).get(0)));
        assertThat(filas("series_entrenamiento", socio)).isEqualTo(20);
        assertThat(filas("sesiones_entrenamiento", socio)).isEqualTo(1);
    }

    /**
     * Dos socios de gimnasios distintos con los mismos ids y en orden contrario: es el caso en
     * que dos transacciones se bloquearían entre sí si no se procesaran ordenadas.
     */
    @RepeatedTest(10)
    void losMismosIdsDesdeDosGimnasiosALaVezNoSeTrabanNiSeMezclan() throws Exception {
        Cuenta ana = crearSocio(gimnasioA), beto = crearSocio(crearGimnasio());
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            ids.add(UUID.randomUUID());
        }
        List<UUID> alReves = invertida(ids);

        List<JsonNode> respuestas = aLaVez(
                () -> sincronizar(ana, envio(ana, sesion(UUID.randomUUID(), null, Instant.now(), series(ids)))),
                () -> sincronizar(beto, envio(beto, sesion(UUID.randomUUID(), null, Instant.now(), series(alReves)))));

        List<String> deAna = estados(respuestas.get(0)), deBeto = invertida(estados(respuestas.get(1)));
        for (int i = 0; i < ids.size(); i++) {
            assertThat(List.of(deAna.get(i), deBeto.get(i))).containsExactlyInAnyOrder("GUARDADA", "RECHAZADA");
        }
        assertThat(filas("series_entrenamiento", ana) + filas("series_entrenamiento", beto)).isEqualTo(20);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM series_entrenamiento s JOIN sesiones_entrenamiento e ON e.id = s.sesion_id "
                + "WHERE s.gimnasio_id <> e.gimnasio_id OR s.socio_id <> e.socio_id", Integer.class)).isZero();
    }
}
