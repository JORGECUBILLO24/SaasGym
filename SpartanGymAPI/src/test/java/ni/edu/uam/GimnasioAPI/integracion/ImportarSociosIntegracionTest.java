package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pasar al sistema los socios que el gimnasio ya tenía en un archivo. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class ImportarSociosIntegracionTest extends GimnasioDePruebaBase {

    private static final String RUTA = "/api/socios/importaciones";
    private final String unico = UUID.randomUUID().toString().substring(0, 8);

    @Test
    void revisarNoGuardaNadaYDiceQueFilasNoEntran() throws Exception {
        LocalDate hoy = FechaNegocio.hoy();
        jdbc.update("UPDATE socios SET cedula = '0010101900001A' WHERE usuario_id = ?", socio);
        JsonNode revision = json(mandar(RUTA + "/revisar", cuerpo(
                fila("Beto", "Ruiz", "002-010190-0001B", correo("beto"), "Mensual", hoy.plusDays(10)),
                fila("Carla", "Paz", "002-010190-0002C", correo("carla"), "mensual", hoy.minusDays(3)),
                fila("Sin", "Cedula", "", correo("sin"), "", null),
                fila("Otra", "Beto", "0020101900001b", correo("otra"), "", null),
                fila("Ana", "Repetida", "001-010190-0001A", correo("ana"), "", null),
                fila("Mal", "Correo", "002-010190-0009Z", "no-es-correo", "", null),
                fila("Plan", "Raro", "002-010190-0008Z", correo("raro"), "Anual", hoy),
                fila("Falta", "Fecha", "002-010190-0007Z", correo("fecha"), "Mensual", null)), admin).andExpect(status().isOk()));

        assertThat(revision.get("entran").asInt()).isEqualTo(2);
        assertThat(revision.get("vencidas").asInt()).isEqualTo(1);
        JsonNode problemas = revision.get("problemas");
        assertThat(problemas.size()).isEqualTo(6);
        assertThat(problemas.get(0).get("fila").asInt()).isEqualTo(3);
        assertThat(problemas.get(0).get("motivo").asString()).contains("cédula");
        assertThat(problemas.get(1).get("motivo").asString()).contains("repetida en el archivo");
        assertThat(problemas.get(2).get("motivo").asString()).contains("Ya hay un socio");
        assertThat(problemas.get(4).get("motivo").asString()).contains("«Anual»");
        assertThat(problemas.get(5).get("motivo").asString()).contains("vence");
        assertThat(socios()).isEqualTo(1);
    }

    @Test
    void entranConSuMembresiaSinCobroNiCorreoYSoloEnSuGimnasio() throws Exception {
        LocalDate hoy = FechaNegocio.hoy();
        jdbc.update("UPDATE sucursales SET principal = (id = ?) WHERE gimnasio_id = ?", norte, gimnasio);
        JsonNode importacion = json(mandar(RUTA, cuerpo(
                fila("Beto", "Ruiz", "002-010190-0001B", correo("beto"), "Mensual", hoy.plusDays(10)),
                fila("Carla", "Paz", "002-010190-0002C", correo("carla"), "Mensual", hoy.minusDays(3)),
                fila("Dora", "Sol", "002-010190-0003D", correo("dora"), "", null)), admin).andExpect(status().isOk()));

        assertThat(importacion.get("importados").asInt()).isEqualTo(3);
        assertThat(estado("beto")).isEqualTo("Activo/Activa");
        assertThat(estado("carla")).isEqualTo("Inactivo/Vencida");
        assertThat(estado("dora")).isEqualTo("Inactivo/");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM socios WHERE sucursal_id = ? AND gimnasio_id = ?", Integer.class, norte, gimnasio)).isEqualTo(3);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM pagos WHERE gimnasio_id = ?", Integer.class, gimnasio)).isZero();
        // Renovar a un importado suma sobre lo que le quedaba.
        String pago = cobrar(id("beto"), mensual, "Efectivo", admin);
        assertThat(venceLa(pago)).isEqualTo(hoy.plusDays(40));
        for (String listado : new String[]{"/api/socios", "/api/operacion/membresias"}) {
            assertThat(leer(listado, admin).toString()).contains("Beto");
        }

        Cuenta ajeno = crearCuenta(crearGimnasio(), "ROLE_ADMIN");
        assertThat(leer(RUTA, ajeno).size()).isZero();
        mandar(RUTA + "/" + importacion.get("id").asString() + "/deshacer", "{}", ajeno).andExpect(status().isNotFound());
        mandar(RUTA + "/revisar", cuerpo(), recepcion).andExpect(status().isForbidden());
    }

    @Test
    void seDeshaceSiNadieLosUso() throws Exception {
        String primera = importar("beto", "002-010190-0001B");
        assertThat(leer(RUTA, admin).get(0).get("sePuedeDeshacer").asBoolean()).isTrue();
        mandar(RUTA + "/" + primera + "/deshacer", "{}", admin).andExpect(status().isOk());
        assertThat(socios()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM usuarios WHERE email = ?", Integer.class, correo("beto"))).isZero();
        mandar(RUTA + "/" + primera + "/deshacer", "{}", admin).andExpect(status().isConflict());

        String segunda = importar("carla", "002-010190-0002C");
        cobrar(id("carla"), mensual, "Efectivo", admin);
        mandar(RUTA + "/" + segunda + "/deshacer", "{}", admin).andExpect(status().isConflict());

        String tercera = importar("dora", "002-010190-0003D");
        jdbc.update("UPDATE socio_importaciones SET creada_en = now() - interval '25 hours' WHERE id = ?::uuid", tercera);
        mandar(RUTA + "/" + tercera + "/deshacer", "{}", admin).andExpect(status().isConflict());
        assertThat(socios()).isEqualTo(3);
    }

    @Test
    void elPlanDelGimnasioLimitaCuantosEntran() throws Exception {
        UUID plan = jdbc.queryForObject("INSERT INTO planes_plataforma (nombre, precio, moneda, max_socios) VALUES (?, 10, 'USD', 1) RETURNING id",
                UUID.class, "Plan " + unico);
        jdbc.update("INSERT INTO suscripciones (gimnasio_id, plan_id) VALUES (?, ?)",
                gimnasio, plan);
        String dos = cuerpo(fila("Beto", "Ruiz", "002-010190-0001B", correo("beto"), "Mensual", FechaNegocio.hoy()),
                fila("Dora", "Sol", "002-010190-0003D", correo("dora"), "Mensual", FechaNegocio.hoy()));
        assertThat(json(mandar(RUTA + "/revisar", dos, admin)).get("aviso").asString()).contains("1 socio ");
        mandar(RUTA, dos, admin).andExpect(status().isConflict());
        assertThat(socios()).isEqualTo(1);
    }

    private String importar(String quien, String cedula) throws Exception {
        return json(mandar(RUTA, cuerpo(fila(quien, "Prueba", cedula, correo(quien), "Mensual", FechaNegocio.hoy().plusDays(5))), admin)
                .andExpect(status().isOk())).get("id").asString();
    }

    private int socios() {
        return jdbc.queryForObject("SELECT count(*) FROM socios WHERE gimnasio_id = ?", Integer.class, gimnasio);
    }

    private UUID id(String quien) {
        return jdbc.queryForObject("SELECT id FROM usuarios WHERE email = ?", UUID.class, correo(quien));
    }

    private String estado(String quien) {
        return jdbc.queryForObject("SELECT s.estado_acceso || '/' || coalesce(m.estado, '') FROM socios s LEFT JOIN membresias_socio m ON m.socio_id = s.usuario_id "
                + "WHERE s.usuario_id = ?", String.class, id(quien));
    }

    private String correo(String quien) {
        return quien + "-" + unico + "@ejemplo.test";
    }

    private static String cuerpo(String... filas) {
        return "{\"archivo\":\"socios.xlsx\",\"filas\":[" + String.join(",", filas) + "]}";
    }

    private static String fila(String nombres, String apellidos, String cedula, String correo, String plan, LocalDate vence) {
        return "{\"nombres\":\"%s\",\"apellidos\":\"%s\",\"cedula\":\"%s\",\"correo\":\"%s\",\"telefono\":\"8888 0000\",\"plan\":\"%s\",\"vence\":%s}"
                .formatted(nombres, apellidos, cedula, correo, plan, vence == null ? "null" : "\"" + vence + "\"");
    }
}
