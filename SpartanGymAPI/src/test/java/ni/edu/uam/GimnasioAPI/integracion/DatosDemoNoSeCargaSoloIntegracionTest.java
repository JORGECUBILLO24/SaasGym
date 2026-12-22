package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.demo.CargarDatosDemo;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

/** Los datos de demostración solo entran con el comando: arrancar la API no carga nada. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class DatosDemoNoSeCargaSoloIntegracionTest extends IntegracionPostgresBase {

    @Autowired private ApplicationContext contexto;
    @Autowired private JdbcTemplate jdbc;

    @Test
    void arrancarLaApiNoCreaElGimnasioDemo() {
        assertThat(contexto.getBeansOfType(CargarDatosDemo.class)).isEmpty();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM gimnasios WHERE slug = 'gimnasio-demo'", Integer.class)).isZero();
    }
}
