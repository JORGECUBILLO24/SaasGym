package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Lo que ve cualquiera en /g/:slug. HOY es miércoles 10 de marzo de 2027. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class GimnasioPublicoIntegracionTest extends SuscripcionesPostgresBase {

    /** Se compara la respuesta entera: un campo de más, de cualquier tabla, hace fallar la prueba. */
    @Test
    void devuelveSoloPlanesHorarioYSucursales() throws Exception {
        UUID gimnasio = crearGimnasio();
        plan(gimnasio, "Anual", 365, "9000.00");
        plan(gimnasio, "Mensual", 30, "900.00");
        sucursal(gimnasio, "Norte", "Km 10, carretera norte", null, "Operativa", false);
        sucursal(gimnasio, "Centro", "Frente al parque", "2255 0101", "Operativa", true);
        sucursal(gimnasio, "Bodega", "Dirección interna", "2255 0999", "Mantenimiento", false);
        horario(gimnasio, "LU,MA,MI,JU,VI,SA", "05:00", "21:00", "2027-03");
        jdbc.update("INSERT INTO dias_especiales (id, gimnasio_id, fecha, cerrado, nota) VALUES (?, ?, ?, TRUE, 'Nota interna')",
                UUID.randomUUID(), gimnasio, LocalDate.of(2027, 3, 12));
        socio(gimnasio, "SocioSecreto");
        crearCuenta(gimnasio, "ROLE_RECEPCIONISTA");

        assertThat(json(pedirDe(gimnasio).andExpect(status().isOk()))).isEqualTo(objectMapper.readTree("""
                {
                  "planes": [
                    {"nombre": "Mensual", "precio": 900.00, "duracionDias": 30},
                    {"nombre": "Anual", "precio": 9000.00, "duracionDias": 365}
                  ],
                  "horario": {"hoy": "2027-03-10", "abierto": true, "semana": [
                    {"fecha": "2027-03-08", "estado": "ABIERTO", "apertura": "05:00", "cierre": "21:00"},
                    {"fecha": "2027-03-09", "estado": "ABIERTO", "apertura": "05:00", "cierre": "21:00"},
                    {"fecha": "2027-03-10", "estado": "ABIERTO", "apertura": "05:00", "cierre": "21:00"},
                    {"fecha": "2027-03-11", "estado": "ABIERTO", "apertura": "05:00", "cierre": "21:00"},
                    {"fecha": "2027-03-12", "estado": "CERRADO", "apertura": null, "cierre": null},
                    {"fecha": "2027-03-13", "estado": "ABIERTO", "apertura": "05:00", "cierre": "21:00"},
                    {"fecha": "2027-03-14", "estado": "CERRADO", "apertura": null, "cierre": null}
                  ]},
                  "sucursales": [
                    {"nombre": "Centro", "direccion": "Frente al parque", "telefono": "2255 0101"},
                    {"nombre": "Norte", "direccion": "Km 10, carretera norte", "telefono": null}
                  ],
                  "pagina": null
                }
                """));
    }

    @Test
    void sinDatosVaVacio() throws Exception {
        assertThat(json(pedirDe(crearGimnasio()).andExpect(status().isOk())))
                .isEqualTo(objectMapper.readTree("{\"planes\":[],\"horario\":null,\"sucursales\":[],\"pagina\":null}"));
    }

    @Test
    void cadaGimnasioVeSoloLoSuyoAunqueLaSesionSeaDeOtro() throws Exception {
        UUID uno = crearGimnasio();
        UUID otro = crearGimnasio();
        for (UUID gimnasio : new UUID[]{uno, otro}) {
            String marca = gimnasio.equals(uno) ? "Uno" : "Otro";
            plan(gimnasio, "Plan " + marca, 30, "900.00");
            sucursal(gimnasio, "Sede " + marca, "Dirección " + marca, null, "Operativa", true);
        }
        horario(otro, "LU,MA,MI,JU,VI,SA,DO", "05:00", "21:00", "2027-03");

        JsonNode deUno = json(pedirDe(uno).andExpect(status().isOk()));
        assertThat(deUno.toString()).contains("Plan Uno", "Sede Uno", "\"horario\":null").doesNotContain("Otro");
        assertThat(json(pedirDe(otro)).toString()).contains("Plan Otro", "Sede Otro").doesNotContain("Uno");

        // El administrador de otro gimnasio, con su sesión abierta, ve el que dice el enlace.
        Cuenta admin = crearCuenta(otro, "ROLE_ADMIN");
        assertThat(json(pedir(get("/api/gimnasio-publico").header("X-Gimnasio-Slug", "gym-" + uno), admin.token())
                .andExpect(status().isOk()))).isEqualTo(deUno);
    }

    @Test
    void unGimnasioSuspendidoRespondeComoLasDemasRutasPublicas() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        plan(gimnasio, "Mensual", 30, "900.00");

        pedirDe(gimnasio).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("GIMNASIO_NO_DISPONIBLE"))
                .andExpect(jsonPath("$.planes").doesNotExist());

        jdbc.update("UPDATE gimnasios SET activo = FALSE WHERE id = ?", gimnasio);
        // Suspendido a mano responde igual: no dice que no existe.
        pedirDe(gimnasio).andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("GIMNASIO_NO_DISPONIBLE"));
    }

    @Test
    void sinSlugOConUnoQueNoEsDeUnGimnasioNoResponde() throws Exception {
        mvc.perform(get("/api/gimnasio-publico")).andExpect(status().isBadRequest());
        String plataforma = jdbc.queryForObject("SELECT slug FROM gimnasios WHERE es_plataforma", String.class);
        for (String slug : new String[]{"no-existe-" + UUID.randomUUID(), plataforma}) {
            mvc.perform(get("/api/gimnasio-publico").header("X-Gimnasio-Slug", slug)).andExpect(status().isNotFound());
        }
    }

    @Test
    void esDeSoloLectura() throws Exception {
        mvc.perform(post("/api/gimnasio-publico").header("X-Gimnasio-Slug", "gym-" + crearGimnasio()))
                .andExpect(status().isUnauthorized());
    }

    /** A las 18:00 de Managua ya es el día siguiente en UTC, que es la hora del servidor. */
    @ParameterizedTest
    @CsvSource({"04:59, false", "05:00, true", "18:30, true", "20:59, true", "21:00, false", "23:59, false"})
    void abiertoSegunLaHoraDeNicaragua(LocalTime hora, boolean abierto) throws Exception {
        UUID gimnasio = crearGimnasio();
        horario(gimnasio, "MI", "05:00", "21:00", "2027-03");
        es(HOY.atTime(hora));

        JsonNode horario = json(pedirDe(gimnasio)).get("horario");
        assertThat(horario.get("hoy").asString()).isEqualTo("2027-03-10");
        assertThat(horario.get("abierto").asBoolean()).isEqualTo(abierto);
    }

    @Test
    void unDiaQueNoAbreNuncaSaleAbierto() throws Exception {
        UUID gimnasio = crearGimnasio();
        horario(gimnasio, "LU", "05:00", "21:00", "2027-03");
        assertThat(json(pedirDe(gimnasio)).get("horario").get("abierto").asBoolean()).isFalse();
    }

    private ResultActions pedirDe(UUID gimnasio) throws Exception {
        return mvc.perform(get("/api/gimnasio-publico").header("X-Gimnasio-Slug", "gym-" + gimnasio).header("Accept", PROBLEMA));
    }

    private void plan(UUID gimnasio, String nombre, int dias, String precio) {
        jdbc.update("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio, beneficios, imagen_url) "
                + "VALUES (?, ?, ?, ?::numeric, 'Beneficio', '/plan.png')", gimnasio, nombre, dias, precio);
    }

    private void sucursal(UUID gimnasio, String nombre, String direccion, String telefono, String estado, boolean principal) {
        jdbc.update("INSERT INTO sucursales (id, gimnasio_id, nombre, ubicacion, telefono, capacidad, horario_apertura, "
                        + "horario_cierre, estado, principal) VALUES (?, ?, ?, ?, ?, 77, '05:00 AM', '09:00 PM', ?, ?)",
                UUID.randomUUID(), gimnasio, nombre, direccion, telefono, estado, principal);
    }

    private void horario(UUID gimnasio, String dias, String abre, String cierra, String meses) {
        jdbc.update("INSERT INTO horario_general (id, gimnasio_id, dias_semana, hora_apertura, hora_cierre, meses) "
                + "VALUES (?, ?, ?, ?::time, ?::time, ?)", UUID.randomUUID(), gimnasio, dias, abre, cierra, meses);
    }
}
