package ni.edu.uam.GimnasioAPI.demo;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.PrintStream;
import java.util.Map;

/**
 * Comando que carga el "Gimnasio Demo" con datos inventados. Se ejecuta a mano (ver docs/datos-demo.md).
 *
 * <p>Es un {@code main} aparte y no un componente de la API: así no puede correr al arrancarla, y al
 * ejecutarlo no se levanta el servidor, ni las tareas programadas, ni Flyway, ni el envío de correos,
 * que tocarían datos de otros gimnasios. Solo abre una conexión e inserta, todo en una transacción.
 */
public final class CargarDatosDemo {

    private CargarDatosDemo() {
    }

    public static void main(String[] args) {
        // Sin Spring Boot, Logback escribe cada sentencia SQL.
        ((Logger) LoggerFactory.getLogger(org.slf4j.Logger.ROOT_LOGGER_NAME)).setLevel(Level.WARN);
        System.exit(ejecutar(System.getenv(), System.out));
    }

    /** @return 0 si el gimnasio demo quedó cargado o ya estaba; 1 si no se pudo y no se creó nada. */
    public static int ejecutar(Map<String, String> entorno, PrintStream salida) {
        String url = entorno.get("SPRING_DATASOURCE_URL");
        String usuario = entorno.get("SPRING_DATASOURCE_USERNAME");
        String claveBase = entorno.get("SPRING_DATASOURCE_PASSWORD");
        // Sin valores por defecto: que nunca cargue en una base que no se eligió.
        if (url == null || url.isBlank() || usuario == null || usuario.isBlank() || claveBase == null) {
            salida.println("No se cargó nada: define SPRING_DATASOURCE_URL, SPRING_DATASOURCE_USERNAME y "
                    + "SPRING_DATASOURCE_PASSWORD con la base de destino.");
            return 1;
        }
        String password;
        try {
            password = ValidacionCuenta.password(entorno.get("DEMO_PASSWORD"));
        } catch (ReglaNegocioException e) {
            salida.println("No se cargó nada: revisa la variable DEMO_PASSWORD. " + e.getMessage());
            return 1;
        }

        DriverManagerDataSource base = new DriverManagerDataSource(url, usuario, claveBase);
        DatosDemo datos = new DatosDemo(new JdbcTemplate(base), new BCryptPasswordEncoder().encode(password));
        try {
            Boolean creado = new TransactionTemplate(new DataSourceTransactionManager(base))
                    .execute(estado -> datos.cargar());
            if (Boolean.TRUE.equals(creado)) {
                datos.resumen().forEach(salida::println);
            } else {
                salida.println("El gimnasio demo (slug " + DatosDemo.SLUG + ") ya existe: no se cambió nada.");
            }
            return 0;
        } catch (DataAccessException | TransactionException e) {
            // Solo la primera línea: el detalle de PostgreSQL puede traer la fila entera.
            String causa = String.valueOf(e.getMostSpecificCause().getMessage()).lines().findFirst().orElse("");
            salida.println("No se cargó nada. La base respondió: " + causa);
            return 1;
        }
    }
}
