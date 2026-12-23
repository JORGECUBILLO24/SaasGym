package ni.edu.uam.GimnasioAPI.integracion;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.web.servlet.ResultActions;
import tools.jackson.databind.JsonNode;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** El administrador edita la página pública de su gimnasio, y solo la del suyo. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class PaginaGimnasioIntegracionTest extends SuscripcionesPostgresBase {

    private static final String FOTO = "data:image/png;base64,"
            + "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==";

    @Test
    void loQueSePublicaSeVeEnLaPaginaYVuelveAlEditor() throws Exception {
        UUID gimnasio = crearGimnasio();
        String admin = crearCuenta(gimnasio, "ROLE_ADMIN").token();
        assertThat(json(editar(admin)).get("pagina").isNull()).isTrue();

        publicar(admin, """
                {"estilo":"FOTO","titulo":"  Fuerza  y\\nconstancia ","descripcion":"Pesas y funcional.","whatsapp":"+505 8888-1111",
                 "facebook":"https://www.facebook.com/ejemplo","instagram":"https://instagram.com/ejemplo",
                 "mapa":"https://maps.app.goo.gl/abc","fotoPrincipal":"%s","galeria":[{"nombre":"Pesas","imagen":"%s"}]}
                """.formatted(FOTO, FOTO)).andExpect(status().isNoContent());

        JsonNode publica = json(ver(gimnasio)).get("pagina");
        assertThat(publica).isEqualTo(objectMapper.readTree("""
                {"estilo":"FOTO","titulo":"Fuerza y constancia","descripcion":"Pesas y funcional.","whatsapp":"50588881111",
                 "facebook":"https://www.facebook.com/ejemplo","instagram":"https://instagram.com/ejemplo",
                 "mapa":"https://maps.app.goo.gl/abc","contacto":true,"conFoto":true,"galeria":["Pesas"]}
                """));
        JsonNode fotos = json(fotos(gimnasio));
        assertThat(fotos.get("principal").asString()).isEqualTo(FOTO);
        assertThat(fotos.get("galeria").get(0).asString()).isEqualTo(FOTO);

        JsonNode editable = json(editar(admin));
        assertThat(editable.get("slug").asString()).isEqualTo("gym-" + gimnasio);
        assertThat(editable.get("pagina").get("fotoPrincipal").asString()).isEqualTo(FOTO);
        assertThat(editable.get("pagina").get("galeria").get(0).get("nombre").asString()).isEqualTo("Pesas");
        assertThat(editable.get("pagina").get("galeria").get(0).get("imagen").asString()).isEqualTo(FOTO);
    }

    /** Ni con el slug del otro en el encabezado: manda el gimnasio de la sesión. */
    @Test
    void unGimnasioNoPuedeEditarNiLeerLaPaginaDeOtro() throws Exception {
        UUID uno = crearGimnasio();
        UUID otro = crearGimnasio();
        String adminUno = crearCuenta(uno, "ROLE_ADMIN").token();
        String adminOtro = crearCuenta(otro, "ROLE_ADMIN").token();
        publicar(adminUno, pagina("De uno")).andExpect(status().isNoContent());

        pedir(put("/api/pagina-gimnasio").header("X-Gimnasio-Slug", "gym-" + uno).content(pagina("De otro")), adminOtro)
                .andExpect(status().isNoContent());

        assertThat(json(ver(uno)).get("pagina").get("titulo").asString()).isEqualTo("De uno");
        assertThat(json(ver(otro)).get("pagina").get("titulo").asString()).isEqualTo("De otro");
        JsonNode editable = json(pedir(get("/api/pagina-gimnasio").header("X-Gimnasio-Slug", "gym-" + uno), adminOtro));
        assertThat(editable.toString()).contains("De otro", "gym-" + otro).doesNotContain("De uno", "gym-" + uno);
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR", "ROLE_SOCIO", "ROLE_SUPERADMIN"})
    void soloElAdministradorLaEdita(String rol) throws Exception {
        UUID gimnasio = crearGimnasio();
        String token = "ROLE_SUPERADMIN".equals(rol) ? plataforma.token() : crearCuenta(gimnasio, rol).token();
        editar(token).andExpect(status().isForbidden());
        publicar(token, pagina("X")).andExpect(status().isForbidden());
        assertThat(json(ver(gimnasio)).get("pagina").isNull()).isTrue();
    }

    @Test
    void sinSesionNoSeEdita() throws Exception {
        mvc.perform(put("/api/pagina-gimnasio").header("X-Gimnasio-Slug", "gym-" + crearGimnasio())
                .contentType("application/json").content(pagina("X"))).andExpect(status().isUnauthorized());
    }

    /** Esconder es no mandarlo: quien mire la respuesta tampoco lo ve. */
    @Test
    void loEscondidoNoSaleDeLaApi() throws Exception {
        UUID gimnasio = crearGimnasio();
        String admin = crearCuenta(gimnasio, "ROLE_ADMIN").token();
        int visible = plan(gimnasio, "Mensual");
        int oculto = plan(gimnasio, "PlanInterno");
        int ajeno = plan(crearGimnasio(), "Ajeno");

        publicar(admin, "{\"estilo\":\"DISCO\",\"planesOcultos\":[%d,%d]}".formatted(oculto, ajeno)).andExpect(status().isNoContent());
        JsonNode publica = json(ver(gimnasio));
        assertThat(publica.get("planes")).hasSize(1);
        assertThat(publica.toString()).contains("Mensual").doesNotContain("PlanInterno");
        JsonNode editable = json(editar(admin));
        assertThat(editable.get("planes")).hasSize(2);
        assertThat(editable.get("planes").get(0).get("id").asInt()).isEqualTo(visible);
        assertThat(editable.get("pagina").get("planesOcultos")).hasSize(1);

        publicar(admin, """
                {"estilo":"DISCO","whatsapp":"88881111","facebook":"https://facebook.com/x","instagram":"https://instagram.com/x",
                 "mapa":"https://maps.app.goo.gl/abc","galeria":[{"nombre":"SalaSecreta","imagen":"%s"}],
                 "mostrar":{"planes":false,"horario":false,"sucursales":false,"galeria":false,"contacto":false}}
                """.formatted(FOTO)).andExpect(status().isNoContent());
        publica = json(ver(gimnasio));
        assertThat(publica.get("planes")).isEmpty();
        assertThat(publica.toString()).doesNotContain("Mensual", "8888", "facebook.com", "instagram.com", "maps.app", "SalaSecreta");
        assertThat(json(fotos(gimnasio)).get("galeria")).isEmpty();
        // Pero el administrador no lo pierde.
        assertThat(json(editar(admin)).toString()).contains("SalaSecreta", "8888", "maps.app");
    }

    @Test
    void sinEditarNoHayFotos() throws Exception {
        assertThat(json(fotos(crearGimnasio()).andExpect(status().isOk())))
                .isEqualTo(objectMapper.readTree("{\"principal\":null,\"galeria\":[]}"));
    }

    @Test
    void unDatoNoValidoNoCambiaLoPublicado() throws Exception {
        UUID gimnasio = crearGimnasio();
        String admin = crearCuenta(gimnasio, "ROLE_ADMIN").token();
        publicar(admin, pagina("Bueno")).andExpect(status().isNoContent());
        publicar(admin, "{\"estilo\":\"OTRO\"}").andExpect(status().isBadRequest());
        publicar(admin, "{\"estilo\":\"DISCO\",\"titulo\":\"<b>x</b>\"}").andExpect(status().is4xxClientError());
        assertThat(json(ver(gimnasio)).get("pagina").get("titulo").asString()).isEqualTo("Bueno");
    }

    private static String pagina(String titulo) {
        return "{\"estilo\":\"RECEPCION\",\"titulo\":\"" + titulo + "\"}";
    }

    private ResultActions editar(String token) throws Exception {
        return pedir(get("/api/pagina-gimnasio"), token);
    }

    private ResultActions publicar(String token, String cuerpo) throws Exception {
        return pedir(put("/api/pagina-gimnasio").content(cuerpo), token);
    }

    private ResultActions ver(UUID gimnasio) throws Exception {
        return mvc.perform(get("/api/gimnasio-publico").header("X-Gimnasio-Slug", "gym-" + gimnasio)).andExpect(status().isOk());
    }

    private ResultActions fotos(UUID gimnasio) throws Exception {
        return mvc.perform(get("/api/gimnasio-publico/fotos").header("X-Gimnasio-Slug", "gym-" + gimnasio));
    }

    private int plan(UUID gimnasio, String nombre) {
        return jdbc.queryForObject("INSERT INTO tipos_membresia (gimnasio_id, nombre, duracion_dias, precio) "
                + "VALUES (?, ?, 30, 900) RETURNING id", Integer.class, gimnasio, nombre);
    }
}
