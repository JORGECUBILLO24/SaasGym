package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.services.ClaveAccesoService.Clave;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** Cada puerta deja una petición esperando: si son muchas, no pueden quedarse con toda la API. */
class PuertaServiceTest {

    private final Clave puerta = new Clave(UUID.randomUUID(), UUID.randomUUID(), "PUERTA", "Entrada", UUID.randomUUID(), false);
    private final MemoryQrWebSessionStore sesiones = new MemoryQrWebSessionStore();
    private final PuertaService servicio = new PuertaService(mock(AsistenciaService.class), sesiones, mock(ConfiguracionAppService.class), mock(JdbcTemplate.class));
    private final ExecutorService hilos = Executors.newCachedThreadPool();

    @AfterEach
    void cerrar() {
        hilos.shutdownNow();
    }

    @Test
    @Timeout(30)
    void cuandoYaEsperanMuchasLaSiguienteRecibeRespuestaEnseguida() throws Exception {
        UUID qr = UUID.randomUUID();
        sesiones.guardar(qr, "huella", Instant.now().plusSeconds(60), QrWebSessionStore.Session.creadorPuerta(puerta.id()));
        for (int i = 0; i < PuertaService.MAXIMO_ESPERANDO; i++) {
            hilos.submit(() -> servicio.esperarEntrada(puerta, List.of(qr), 20));
        }
        while (servicio.cupo.availablePermits() > 0) {
            Thread.sleep(10);
        }
        Instant inicio = Instant.now();
        assertThat(servicio.esperarEntrada(puerta, List.of(qr), 20).estado()).isEqualTo("ESPERANDO");
        assertThat(Duration.between(inicio, Instant.now())).isLessThan(Duration.ofSeconds(5));
    }
}
