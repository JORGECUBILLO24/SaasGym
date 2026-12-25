package ni.edu.uam.GimnasioAPI.integracion;

import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/** Un listado hace las mismas consultas con pocos socios que con muchos: si no, crece hasta no responder. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class ListadosRapidosIntegracionTest extends GimnasioDePruebaBase {

    private static final List<String> LISTADOS = List.of("/api/socios", "/api/operacion/pagos", "/api/operacion/membresias", "/api/rutinas",
            "/api/operacion/asistencias/recientes", "/api/operacion/recepcion/inicio", "/api/operacion/entrenador/clientes", "/api/ventas/productos", "/api/personal");

    @Autowired private EntityManagerFactory fabrica;

    @Test
    void lasConsultasNoCrecenConLosSocios() throws Exception {
        UUID entrenador = personal(gimnasio, centro, "ROLE_ENTRENADOR").id();
        llenar(3, entrenador);
        Map<String, Long> conPocos = consultas(admin);
        llenar(25, entrenador);
        Map<String, Long> conMuchos = consultas(admin);

        assertThat(conMuchos).isEqualTo(conPocos);
        assertThat(conMuchos.values()).allMatch(cuantas -> cuantas <= 15, "como mucho 15 consultas");
    }

    @Test
    void recepcionSigueViendoSoloSuSucursalYSuGimnasio() throws Exception {
        UUID otro = crearGimnasio();
        UUID ajeno = socio(otro, sucursal(otro, "Centro"), "Ajeno").id();
        jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora, estado_acceso) VALUES (?, ?, now(), 'Permitido')", otro, ajeno);
        UUID delNorte = socio(gimnasio, norte, "Norte").id();
        for (UUID quien : List.of(socio, delNorte)) {
            cobrar(quien, mensual, "Efectivo", admin);
            jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora, estado_acceso) VALUES (?, ?, now(), 'Permitido')", gimnasio, quien);
        }

        JsonNode inicio = leer("/api/operacion/recepcion/inicio", recepcion);
        assertThat(inicio.get("sociosActivos").asInt()).isEqualTo(1);
        assertThat(inicio.get("pagosRecientes").size()).isEqualTo(1);
        assertThat(leer("/api/operacion/recepcion/inicio", admin).get("sociosActivos").asInt()).isEqualTo(2);
        for (String listado : List.of("/api/operacion/pagos", "/api/operacion/membresias", "/api/operacion/asistencias/recientes", "/api/socios")) {
            assertThat(leer(listado, recepcion).size()).as(listado).isEqualTo(1);
            assertThat(leer(listado, admin).size()).as(listado).isEqualTo(2);
        }
    }

    private void llenar(int cuantos, UUID entrenador) throws Exception {
        for (int i = 0; i < cuantos; i++) {
            UUID nuevo = socio(gimnasio, i % 2 == 0 ? centro : norte, "Socio" + i).id();
            cobrar(nuevo, mensual, "Efectivo", admin);
            vender(producto(gimnasio, centro, "Agua " + UUID.randomUUID(), 20, 5), 1, "Efectivo", admin);
            jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora, estado_acceso) VALUES (?, ?, now(), 'Permitido')", gimnasio, nuevo);
            jdbc.update("INSERT INTO rutinas (id, gimnasio_id, socio_id, entrenador_id, nombre, objetivo) VALUES (?, ?, ?, ?, 'Fuerza', 'Fuerza')",
                    UUID.randomUUID(), gimnasio, nuevo, entrenador);
            personal(gimnasio, centro, "ROLE_ENTRENADOR");
        }
    }

    private Map<String, Long> consultas(Cuenta quien) throws Exception {
        Statistics cuenta = fabrica.unwrap(SessionFactory.class).getStatistics();
        cuenta.setStatisticsEnabled(true);
        try {
            Map<String, Long> porListado = new TreeMap<>();
            for (String listado : LISTADOS) {
                leer(listado, quien);
                cuenta.clear();
                leer(listado, quien);
                porListado.put(listado, cuenta.getPrepareStatementCount());
            }
            return porListado;
        } finally {
            cuenta.setStatisticsEnabled(false);
        }
    }
}
