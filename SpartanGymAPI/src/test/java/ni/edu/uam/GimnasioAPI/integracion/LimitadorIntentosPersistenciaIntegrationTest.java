package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.exceptions.DemasiadosIntentosException;
import ni.edu.uam.GimnasioAPI.security.JdbcAlmacenIntentosRateLimit;
import ni.edu.uam.GimnasioAPI.security.LimitadorIntentos;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;

@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class LimitadorIntentosPersistenciaIntegrationTest extends IntegracionPostgresBase {

    @Autowired private LimitadorIntentos limitador;
    @Autowired private JdbcTemplate jdbcTemplate;
    @Autowired private PlatformTransactionManager transactionManager;

    @Test
    void comparteContadoresEntreInstanciasYReiniciarLosBorra() {
        String clave = "integracion:" + UUID.randomUUID();
        LimitadorIntentos segundaInstancia = new LimitadorIntentos(
                new JdbcAlmacenIntentosRateLimit(jdbcTemplate, transactionManager)
        );
        LimitadorIntentos.Regla regla = new LimitadorIntentos.Regla(2, 60);

        try {
            limitador.registrar(clave, regla);
            segundaInstancia.registrar(clave, regla);

            assertThatThrownBy(() -> segundaInstancia.verificar(clave, regla))
                    .isInstanceOf(DemasiadosIntentosException.class);

            segundaInstancia.reiniciar(clave);
            assertThatCode(() -> limitador.verificar(clave, regla)).doesNotThrowAnyException();
        } finally {
            limitador.reiniciar(clave);
        }
    }

    @Test
    void llamadasConcurrentesDeDosInstanciasNoSuperanElMaximo() throws Exception {
        String clave = "concurrente:" + UUID.randomUUID();
        int maximo = 3;
        int total = 12;
        LimitadorIntentos segundaInstancia = new LimitadorIntentos(
                new JdbcAlmacenIntentosRateLimit(jdbcTemplate, transactionManager)
        );
        LimitadorIntentos.Regla regla = new LimitadorIntentos.Regla(maximo, 60);
        ExecutorService executor = Executors.newFixedThreadPool(8);
        CountDownLatch inicio = new CountDownLatch(1);

        try {
            List<Future<Boolean>> intentos = new ArrayList<>();
            for (int i = 0; i < total; i++) {
                LimitadorIntentos instancia = i % 2 == 0 ? limitador : segundaInstancia;
                intentos.add(executor.submit(() -> {
                    inicio.await();
                    try {
                        instancia.registrar(clave, regla);
                        return true;
                    } catch (DemasiadosIntentosException e) {
                        return false;
                    }
                }));
            }

            inicio.countDown();
            int permitidos = 0;
            for (Future<Boolean> intento : intentos) {
                if (intento.get(30, TimeUnit.SECONDS)) {
                    permitidos++;
                }
            }

            assertEquals(maximo, permitidos);
        } finally {
            executor.shutdownNow();
            limitador.reiniciar(clave);
        }
    }
}
