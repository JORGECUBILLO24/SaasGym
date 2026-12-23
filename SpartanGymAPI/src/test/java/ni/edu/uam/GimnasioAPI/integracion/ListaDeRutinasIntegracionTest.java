package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/** La lista de rutinas asignadas: quitar una sin perder historial, su orden y sus nombres. */
class ListaDeRutinasIntegracionTest extends SuscripcionesPostgresBase {

    private UUID gimnasio;
    private Cuenta admin;
    private Cuenta cuentaSocio;
    private Cuenta entrenadorDeOtra;
    private UUID rutina;
    private Long ejercicio;

    @BeforeEach
    void prepararRutinaAsignada() throws Exception {
        gimnasio = crearGimnasio();
        admin = crearCuenta(gimnasio, "ROLE_ADMIN");
        UUID centro = sucursal("Centro");
        cuentaSocio = crearCuenta(gimnasio, "ROLE_SOCIO");
        jdbc.update("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Ana', 'Prueba', ?)",
                cuentaSocio.id(), gimnasio, centro);
        UUID entrenador = entrenador(centro).id();
        entrenadorDeOtra = entrenador(sucursal("Norte"));
        ejercicio = jdbc.queryForObject("SELECT MIN(id) FROM ejercicios", Long.class);
        pedir(post("/api/rutinas").content("""
                {"idSocio":"%s","idEntrenador":"%s","nombre":"Fuerza","detalles":[{"idEjercicio":%d,"series":3,"repeticiones":10}]}
                """.formatted(cuentaSocio.id(), entrenador, ejercicio)), admin.token());
        rutina = jdbc.queryForObject("SELECT id FROM rutinas WHERE gimnasio_id = ?", UUID.class, gimnasio);
        pedir(post("/api/rutinas/" + rutina + "/ejercicios/" + ejercicio + "/completar").content("{\"completado\":true}"),
                cuentaSocio.token());
    }

    @Test
    void elSocioDejaDeVerlaYSuHistorialQueda() throws Exception {
        assertThat(cuantasVe("/api/operacion/socio/" + cuentaSocio.id() + "/rutinas", cuentaSocio)).isEqualTo(1);

        assertThat(estado(delete("/api/rutinas/" + rutina), admin)).isEqualTo(204);

        assertThat(cuantasVe("/api/operacion/socio/" + cuentaSocio.id() + "/rutinas", cuentaSocio)).isZero();
        assertThat(cuantasVe("/api/rutinas", admin)).isZero();
        assertThat(contar("rutinas")).isEqualTo(1);
        assertThat(contar("detalle_rutinas")).isEqualTo(1);
        assertThat(contar("ejercicios_completados")).isEqualTo(1);
        // Quitarla otra vez no es un error, y ya no se puede editar.
        assertThat(estado(delete("/api/rutinas/" + rutina), admin)).isEqualTo(204);
        assertThat(estado(put("/api/rutinas/" + rutina).content("{}"), admin)).isEqualTo(404);
    }

    @Test
    void unEntrenadorDeOtraSucursalNiElSocioPuedenQuitarla() throws Exception {
        assertThat(estado(delete("/api/rutinas/" + rutina), entrenadorDeOtra)).isEqualTo(403);
        assertThat(estado(delete("/api/rutinas/" + rutina), cuentaSocio)).isEqualTo(403);
        assertThat(cuantasVe("/api/rutinas", admin)).isEqualTo(1);
    }

    @Test
    void lasVigentesVanPrimeroDeLaMasRecienteYLasVencidasAlFinal() throws Exception {
        otraRutina("Vencida reciente", "now()", "CURRENT_DATE - 30", "CURRENT_DATE - 2");
        otraRutina("Vigente vieja", "now() - interval '10 days'", "CURRENT_DATE - 10", "NULL");

        for (String ruta : new String[]{"/api/rutinas", "/api/operacion/socio/" + cuentaSocio.id() + "/rutinas"}) {
            var lista = new tools.jackson.databind.ObjectMapper()
                    .readTree(pedir(get(ruta), admin.token()).andReturn().getResponse().getContentAsString());
            assertThat(lista.valueStream().map(r -> r.get("nombre").asString()))
                    .containsExactly("Fuerza", "Vigente vieja", "Vencida reciente");
        }
    }

    @Test
    void unNombreConDefinicionSeGuardaConTilde() throws Exception {
        jdbc.update("DELETE FROM ejercicios_completados WHERE gimnasio_id = ?", gimnasio);
        var cuerpo = "{\"idSocio\":\"%s\",\"idEntrenador\":\"%s\",\"nombre\":\"Rutina Definicion\",\"detalles\":[{\"idEjercicio\":%d}]}"
                .formatted(cuentaSocio.id(), jdbc.queryForObject("SELECT entrenador_id FROM rutinas WHERE id = ?", UUID.class, rutina), ejercicio);
        assertThat(estado(post("/api/rutinas").content(cuerpo), admin)).isEqualTo(200);

        assertThat(jdbc.queryForList("SELECT nombre FROM rutinas WHERE gimnasio_id = ?", String.class, gimnasio))
                .contains("Rutina Definición");
    }

    private void otraRutina(String nombre, String asignada, String inicio, String fin) {
        jdbc.update("INSERT INTO rutinas (id, gimnasio_id, socio_id, entrenador_id, nombre, fecha_asignacion, fecha_inicio, fecha_fin) "
                + "SELECT gen_random_uuid(), gimnasio_id, socio_id, entrenador_id, ?, " + asignada + ", " + inicio + ", " + fin
                + " FROM rutinas WHERE id = ?", nombre, rutina);
    }

    private UUID sucursal(String nombre) {
        return jdbc.queryForObject("INSERT INTO sucursales (gimnasio_id, nombre, ubicacion, capacidad, horario_apertura, horario_cierre) "
                + "VALUES (?, ?, 'Managua', 50, '06:00', '21:00') RETURNING id", UUID.class, gimnasio, nombre);
    }

    private Cuenta entrenador(UUID sucursal) {
        Cuenta cuenta = crearCuenta(gimnasio, "ROLE_ENTRENADOR");
        jdbc.update("INSERT INTO personal (usuario_id, gimnasio_id, nombres, apellidos, sucursal_id) VALUES (?, ?, 'Luis', 'Prueba', ?)",
                cuenta.id(), gimnasio, sucursal);
        return cuenta;
    }

    private int estado(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder peticion, Cuenta cuenta) throws Exception {
        return pedir(peticion, cuenta.token()).andReturn().getResponse().getStatus();
    }

    private int cuantasVe(String ruta, Cuenta cuenta) throws Exception {
        return new tools.jackson.databind.ObjectMapper().readTree(pedir(get(ruta), cuenta.token()).andReturn().getResponse().getContentAsString()).size();
    }

    private int contar(String tabla) {
        String filtro = tabla.equals("detalle_rutinas") ? "rutina_id = ?" : "gimnasio_id = ?";
        return jdbc.queryForObject("SELECT COUNT(*) FROM " + tabla + " WHERE " + filtro, Integer.class,
                tabla.equals("detalle_rutinas") ? rutina : gimnasio);
    }
}
