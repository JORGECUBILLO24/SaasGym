package ni.edu.uam.GimnasioAPI.integracion;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.Appender;
import ni.edu.uam.GimnasioAPI.services.IncidentesService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Cuando algo falla en el servidor, quien administra la plataforma se entera sin leer los logs. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class SistemaIntegracionTest extends SuscripcionesPostgresBase {

    private static final Logger LOG = LoggerFactory.getLogger("ni.edu.uam.GimnasioAPI.pruebas.Fallo");
    @Autowired private IncidentesService incidentes;

    @BeforeEach
    void vaciar() {
        incidentes.guardar();
        jdbc.update("DELETE FROM incidentes");
        jdbc.update("DELETE FROM correos_pendientes");
        clearInvocations(notificacionService);
    }

    @Test
    void variosErroresIgualesSonUnoYSeAvisaUnaVez() throws Exception {
        for (int i = 0; i < 3; i++) {
            fallarAlCobrar("persona" + i + "@ejemplo.test");
        }
        incidentes.guardar();

        JsonNode sistema = json(pedir(get("/api/plataforma/sistema"), plataforma.token()).andExpect(status().isOk()));
        JsonNode incidente = sistema.get("incidentes").get(0);
        assertThat(sistema.get("incidentes").size()).isOne();
        assertThat(incidente.get("veces").asInt()).isEqualTo(3);
        assertThat(incidente.get("mensaje").asString()).isEqualTo("No se pudo cobrar a {}");
        // Ni el dato ni el texto de la excepción: podrían traer datos de un cliente.
        assertThat(sistema.toString()).doesNotContain("persona", "detalle privado");
        verify(notificacionService, atLeastOnce()).enviarCorreoPlataforma(eq(plataforma.correo()), any(), any(), any());

        clearInvocations(notificacionService);
        fallarAlCobrar("otra");
        incidentes.guardar();
        verify(notificacionService, never()).enviarCorreoPlataforma(any(), any(), any(), any());
    }

    private static void fallarAlCobrar(String persona) {
        LOG.error("No se pudo cobrar a {}", persona, new IllegalStateException("detalle privado"));
    }

    @Test
    void siSeReinicianLosLogsVuelveAEscuchar() {
        // Pasa cuando otro contexto de Spring arranca en el mismo proceso: los oyentes se sueltan sin avisar.
        ch.qos.logback.classic.Logger raiz = (ch.qos.logback.classic.Logger) LoggerFactory.getLogger(Logger.ROOT_LOGGER_NAME);
        List<Appender<ILoggingEvent>> oyentes = new ArrayList<>();
        raiz.iteratorForAppenders().forEachRemaining(oyentes::add);
        oyentes.stream().filter(o -> o.getClass().getName().startsWith(IncidentesService.class.getName())).forEach(o -> {
            raiz.detachAppender(o);
            o.stop();
        });

        incidentes.guardar();
        LOG.error("Falla rara");
        incidentes.guardar();
        assertThat(jdbc.queryForObject("SELECT SUM(veces) FROM incidentes", Integer.class)).isOne();
    }

    @Test
    void unAvisoNormalNoEsUnIncidente() {
        LOG.warn("Todo bien");
        incidentes.guardar();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM incidentes", Integer.class)).isZero();
    }

    @Test
    void resueltoSeQuitaDeLaListaYVuelveSiSeRepite() throws Exception {
        LOG.error("Falla rara");
        incidentes.guardar();
        String id = jdbc.queryForObject("SELECT huella FROM incidentes", String.class);

        pedir(post("/api/plataforma/sistema/incidentes/" + id + "/resolver"), plataforma.token()).andExpect(status().isOk())
                .andExpect(jsonPath("$.incidentes").isEmpty());
        LOG.error("Falla rara");
        incidentes.guardar();
        pedir(get("/api/plataforma/sistema"), plataforma.token()).andExpect(jsonPath("$.incidentes[0].veces").value(1));
    }

    @Test
    void enseñaLosCorreosQueNoSalieron() throws Exception {
        jdbc.update("INSERT INTO correos_pendientes (contenido, asunto, estado, ultimo_error) VALUES ('{}', 'Hola', 'Fallido', 'clave inválida')");
        pedir(get("/api/plataforma/sistema"), plataforma.token())
                .andExpect(jsonPath("$.correo.fallidos").value(1))
                .andExpect(jsonPath("$.correo.ultimoError").value("clave inválida"))
                .andExpect(jsonPath("$.correo.configurado").value(false));
    }

    @Test
    void soloLaPlataformaLoVe() throws Exception {
        pedir(get("/api/plataforma/sistema"), crearCuenta(crearGimnasio(), "ROLE_ADMIN").token()).andExpect(status().isForbidden());
    }
}
