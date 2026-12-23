package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Avisos y códigos de respuesta que se corrigieron antes de la v1.0. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class DetallesV1IntegracionTest extends SuscripcionesPostgresBase {

    @Test
    void unGimnasioSuspendidoAManoDiceQueNoEstaDisponibleSinDarElMotivo() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta socio = conClave(gimnasio, "ROLE_SOCIO");
        jdbc.update("UPDATE gimnasios SET activo = FALSE WHERE id = ?", gimnasio);

        for (ResultActions respuesta : new ResultActions[]{
                mvc.perform(conSlug(get("/api/configuracion"), gimnasio)),
                mvc.perform(conSlug(get("/api/gimnasio-publico"), gimnasio)),
                entrar(gimnasio, socio, CLAVE),
                entrar(gimnasio, socio, "OtraClave999!")}) {
            respuesta.andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("GIMNASIO_NO_DISPONIBLE"))
                    .andExpect(jsonPath("$.detail").value(containsString("no está disponible")))
                    .andExpect(jsonPath("$.detail").value(not(containsString("suspend"))))
                    .andExpect(jsonPath("$.detail").value(not(containsString("pago"))));
        }
    }

    @Test
    void siRecepcionRepiteUnCorreoElAvisoEsParaRecepcion() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta yaExiste = crearCuenta(gimnasio, "ROLE_SOCIO");
        String recepcion = crearCuenta(gimnasio, "ROLE_RECEPCIONISTA").token();

        pedir(conSlug(post("/api/auth/register"), gimnasio).content(registro(yaExiste.correo()))
                .header("X-Forwarded-For", "ip-" + UUID.randomUUID()), recepcion)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Ese correo ya está en uso. Si el socio ya está registrado, búscalo en Socios; si no, usa otro correo."));
    }

    @Test
    void unSocioConSesionNoRecibeElAvisoDeRecepcion() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta yaExiste = crearCuenta(gimnasio, "ROLE_SOCIO");
        String socio = crearCuenta(gimnasio, "ROLE_SOCIO").token();

        pedir(conSlug(post("/api/auth/register"), gimnasio).content(registro(yaExiste.correo()))
                .header("X-Forwarded-For", "ip-" + UUID.randomUUID()), socio)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value(containsString("No pudimos crear la cuenta")));
    }

    @Test
    void unaEntradaSinSocioResponde400ConUnMensajeClaro() throws Exception {
        String recepcion = crearCuenta(crearGimnasio(), "ROLE_RECEPCIONISTA").token();

        for (String cuerpo : new String[]{"{}", "{\"idSocio\":null}"}) {
            pedir(post("/api/asistencias/check-in").content(cuerpo), recepcion)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Indica qué socio está entrando."));
        }
    }

    @Test
    void borrarUnPlanDeOtroGimnasioOQueNoExisteResponde404() throws Exception {
        UUID uno = crearGimnasio();
        UUID otro = crearGimnasio();
        String admin = crearCuenta(uno, "ROLE_ADMIN").token();
        int ajeno = plan(otro);
        int propio = plan(uno);

        pedir(delete("/api/membresias/tipos/" + ajeno), admin).andExpect(status().isNotFound());
        pedir(delete("/api/membresias/tipos/999999"), admin).andExpect(status().isNotFound());
        assertThat(cuantos("tipos_membresia", ajeno)).isEqualTo(1);

        pedir(delete("/api/membresias/tipos/" + propio), admin).andExpect(status().isNoContent());
        assertThat(cuantos("tipos_membresia", propio)).isZero();
    }

    @Test
    void borrarUnProductoDeOtroGimnasioOQueNoExisteResponde404() throws Exception {
        UUID uno = crearGimnasio();
        UUID otro = crearGimnasio();
        String admin = crearCuenta(uno, "ROLE_ADMIN").token();
        UUID ajeno = producto(otro);
        UUID propio = producto(uno);

        pedir(delete("/api/inventario/" + ajeno), admin).andExpect(status().isNotFound());
        pedir(delete("/api/inventario/" + UUID.randomUUID()), admin).andExpect(status().isNotFound());
        assertThat(cuantos("productos_inventario", ajeno)).isEqualTo(1);

        pedir(delete("/api/inventario/" + propio), admin).andExpect(status().isNoContent());
        assertThat(cuantos("productos_inventario", propio)).isZero();
    }

    private static MockHttpServletRequestBuilder conSlug(MockHttpServletRequestBuilder peticion, UUID gimnasio) {
        return peticion.header("X-Gimnasio-Slug", "gym-" + gimnasio).header("Accept", PROBLEMA)
                .contentType(MediaType.APPLICATION_JSON);
    }

    private static String registro(String correo) {
        return """
                {"nombres":"Socio","apellidos":"Prueba","email":"%s","password":"%s"}
                """.formatted(correo, CLAVE);
    }

    private int plan(UUID gimnasio) {
        return jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, 'Mensual', 30, 900) RETURNING id", Integer.class, gimnasio);
    }

    private UUID producto(UUID gimnasio) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO productos_inventario (id, gimnasio_id, nombre, categoria, precio, stock) "
                + "VALUES (?, ?, 'Agua', 'Bebidas', 20, 5)", id, gimnasio);
        return id;
    }

    private int cuantos(String tabla, Object id) {
        return jdbc.queryForObject("SELECT count(*) FROM " + tabla + " WHERE id = ?", Integer.class, id);
    }
}
