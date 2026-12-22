package ni.edu.uam.GimnasioAPI.integracion;

import jakarta.servlet.http.Cookie;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.CookieSesion;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.services.AuthService;
import ni.edu.uam.GimnasioAPI.services.GoogleLoginService;
import ni.edu.uam.GimnasioAPI.services.TenantLookupService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.hamcrest.Matchers.containsStringIgnoringCase;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Al cumplirse la fecha nadie usa nada, sin tarea programada, y solo el dueño sabe por qué. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class SuspensionPorPagoIntegracionTest extends SuscripcionesPostgresBase {

    @Autowired private AuthService authService;
    @Autowired private GoogleLoginService googleLoginService;
    @Autowired private UsuarioRepository usuarioRepository;
    @Autowired private TenantLookupService tenantLookupService;

    @Test
    void laSesionAbiertaDuraHastaElUltimoMinutoDelMargen() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta dueno = conClave(gimnasio, "ROLE_ADMIN");
        conCobroHasta(gimnasio, HOY);

        // El 13 a las 23:59 de Managua ya es 14 en UTC.
        es(HOY.plusDays(3).atTime(23, 59, 59));
        personal(dueno).andExpect(status().isOk());
        entrar(gimnasio, dueno, CLAVE).andExpect(status().isOk());

        es(HOY.plusDays(4).atStartOfDay());
        personal(dueno).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("SUSCRIPCION_VENCIDA"));
        entrar(gimnasio, dueno, CLAVE).andExpect(status().isForbidden());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_ADMIN", "ROLE_SUPERADMIN"})
    void conSuContrasenaElDuenoVeQueDebeRenovar(String rol) throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Cuenta dueno = conClave(gimnasio, rol);

        entrar(gimnasio, dueno, CLAVE).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("SUSCRIPCION_VENCIDA"))
                .andExpect(jsonPath("$.detail").value(containsStringIgnoringCase("renu")))
                .andExpect(jsonPath("$.token").doesNotExist())
                .andExpect(header().doesNotExist("Set-Cookie"));
        personal(dueno).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.codigo").value("SUSCRIPCION_VENCIDA"))
                .andExpect(jsonPath("$.detail").value(containsStringIgnoringCase("renu")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR", "ROLE_SOCIO"})
    void aLosDemasNoSeLesHablaDePagos(String rol) throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Cuenta cuenta = conClave(gimnasio, rol);

        sinHablarDePagos(entrar(gimnasio, cuenta, CLAVE).andExpect(status().isForbidden())
                .andExpect(header().doesNotExist("Set-Cookie")));
        sinHablarDePagos(pedir(get("/api/operacion/me"), cuenta.token()).andExpect(status().isUnauthorized()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"ROLE_ADMIN", "ROLE_SOCIO"})
    void conLaContrasenaMalNoSeSabeQueEstaSuspendido(String rol) throws Exception {
        UUID suspendido = gimnasioSuspendidoPorPago();
        UUID normal = crearGimnasio();

        String enSuspendido = cuerpo(entrar(suspendido, conClave(suspendido, rol), "OtraClave999!").andExpect(status().isBadRequest()));
        String enNormal = cuerpo(entrar(normal, conClave(normal, rol), "OtraClave999!").andExpect(status().isBadRequest()));

        assertThat(enSuspendido).isEqualTo(enNormal);
    }

    @Test
    void losIntentosFallidosTambienSeCuentanEnUnSuspendido() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Cuenta dueno = conClave(gimnasio, "ROLE_ADMIN");
        for (int i = 0; i < 8; i++) {
            entrar(gimnasio, dueno, "OtraClave999!").andExpect(status().isBadRequest());
        }

        entrar(gimnasio, dueno, CLAVE).andExpect(status().isTooManyRequests());
    }

    @Test
    void unaCuentaDesactivadaOSinVerificarNoSaltaElOrden() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Cuenta inactiva = conClave(gimnasio, "ROLE_ADMIN");
        jdbc.update("UPDATE usuarios SET activo = FALSE WHERE id = ?", inactiva.id());
        Cuenta sinVerificar = conClave(gimnasio, "ROLE_SOCIO");
        jdbc.update("UPDATE usuarios SET correo_verificado = FALSE WHERE id = ?", sinVerificar.id());

        entrar(gimnasio, inactiva, CLAVE).andExpect(status().isBadRequest());
        // No se le manda un código que después no podría usar.
        sinHablarDePagos(entrar(gimnasio, sinVerificar, CLAVE).andExpect(status().isForbidden()));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM codigos_verificacion_correo WHERE usuario_id = ?",
                Integer.class, sinVerificar.id())).isZero();
        // Su sesión vieja tampoco le cuenta de pagos.
        sinHablarDePagos(personal(inactiva).andExpect(status().isUnauthorized()));
    }

    @Test
    void quienDejoDeSerDuenoNoVeElMotivoConSuSesionVieja() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Cuenta degradado = conClave(gimnasio, "ROLE_ADMIN");
        jdbc.update("UPDATE usuarios SET rol_id = (SELECT id FROM roles WHERE nombre = 'ROLE_RECEPCIONISTA') WHERE id = ?", degradado.id());
        Cuenta conSesionCerrada = conClave(gimnasio, "ROLE_ADMIN");
        jdbc.update("UPDATE usuarios SET auth_version = auth_version + 1 WHERE id = ?", conSesionCerrada.id());

        sinHablarDePagos(personal(degradado).andExpect(status().isUnauthorized()));
        sinHablarDePagos(personal(conSesionCerrada).andExpect(status().isUnauthorized()));
    }

    @Test
    void laCookieDelPanelTambienSeCorta() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Cuenta dueno = conClave(gimnasio, "ROLE_ADMIN");
        Cookie cookie = new Cookie(CookieSesion.NOMBRE, dueno.token().substring("Bearer ".length()));

        mvc.perform(get("/api/personal").cookie(cookie).header("Accept", PROBLEMA))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("SUSCRIPCION_VENCIDA"));
        mvc.perform(get("/api/personal").cookie(cookie).header("Accept", PROBLEMA).header("X-Gimnasio-Slug", "gym-" + gimnasio))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void conGooglePasaLoMismoQueConContrasena() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Object original = ReflectionTestUtils.getField(googleLoginService, "decoder");
        // La credencial de esta prueba es el correo: Google ya dijo que es de quien entra.
        JwtDecoder deMentira = correo -> Jwt.withTokenValue(correo).header("alg", "none").subject("sub-" + correo)
                .claim("email", correo).expiresAt(Instant.now().plusSeconds(60)).build();
        ReflectionTestUtils.setField(googleLoginService, "decoder", deMentira);
        try {
            google(gimnasio, conClave(gimnasio, "ROLE_ADMIN").correo()).andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.codigo").value("SUSCRIPCION_VENCIDA"))
                    .andExpect(header().doesNotExist("Set-Cookie"));
            sinHablarDePagos(google(gimnasio, conClave(gimnasio, "ROLE_SOCIO").correo()).andExpect(status().isForbidden()));
            // Sin cuenta aquí, la respuesta es la de siempre.
            google(gimnasio, "nadie@integracion.test").andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        } finally {
            ReflectionTestUtils.setField(googleLoginService, "decoder", original);
        }
    }

    @Test
    void lasRutasPublicasTampocoFuncionan() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Cuenta dueno = conClave(gimnasio, "ROLE_ADMIN");
        String correo = "\"email\":\"" + dueno.correo() + "\"";

        for (MockHttpServletRequestBuilder intento : List.of(
                post("/api/auth/register").content("""
                        {"nombres":"Ana","apellidos":"Prueba","email":"nueva-%s@integracion.test","password":"%s"}
                        """.formatted(UUID.randomUUID(), CLAVE)),
                post("/api/auth/verificar-correo").content("{" + correo + ",\"codigo\":\"123456\"}"),
                post("/api/auth/reenviar-codigo").content("{" + correo + "}"),
                post("/api/auth/forgot-password").content("{" + correo + "}"),
                post("/api/auth/reset-password").content("{\"token\":\"x\",\"password\":\"" + CLAVE + "\"}"),
                get("/api/sucursales/disponibles"))) {
            sinHablarDePagos(conSlug(intento, gimnasio).andExpect(status().isForbidden()));
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM usuarios WHERE gimnasio_id = ?", Integer.class, gimnasio)).isEqualTo(1);
    }

    @Test
    void laMarcaSigueParaPoderPintarElInicioDeSesion() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();

        conSlug(get("/api/configuracion"), gimnasio).andExpect(status().isOk());
        // Suspendido a mano sigue como siempre: ni la marca.
        suspenderAMano(gimnasio);
        conSlug(get("/api/configuracion"), gimnasio).andExpect(status().isNotFound());
    }

    @Test
    void laSuspensionManualMandaSobreLaDePago() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Cuenta dueno = conClave(gimnasio, "ROLE_ADMIN");
        suspenderAMano(gimnasio);

        entrar(gimnasio, dueno, CLAVE).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("GIMNASIO_NO_ENCONTRADO"));
        sinHablarDePagos(personal(dueno).andExpect(status().isUnauthorized()));
    }

    /** Por aquí pasan el login, Google, el código del correo y el cambio de contraseña. */
    @Test
    void ningunCaminoEmiteUnaSesionSiSeSuspendioMientrasEntraba() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Cuenta dueno = conClave(gimnasio, "ROLE_ADMIN");
        Cuenta socio = conClave(gimnasio, "ROLE_SOCIO");
        TenantContext.setTenant(gimnasio);

        assertThat(catchThrowable(() -> authService.cambiarPasswordPropia(dueno.correo(), CLAVE, "OtraClave999!")))
                .hasMessageContaining("suscripción");
        assertThat(catchThrowable(() -> authService.cambiarPasswordPropia(socio.correo(), CLAVE, "OtraClave999!")))
                .isNotNull().satisfies(e -> assertThat(e.getMessage()).doesNotContainIgnoringCase("suscrip"));
        // Y no queda nada a medias: la contraseña sigue siendo la de antes.
        assertThat(passwordEncoder.matches(CLAVE, usuarioRepository.findById(dueno.id()).orElseThrow().getPasswordHash())).isTrue();
    }

    @Test
    void alPagarVuelvenAEntrarPeroLasSesionesDeAntesNoReviven() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta dueno = conClave(gimnasio, "ROLE_ADMIN");
        conCobroHasta(gimnasio, HOY);
        personal(dueno).andExpect(status().isOk());
        es(HOY.plusDays(5));

        pagar(gimnasio, 1);

        personal(dueno).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        entrar(gimnasio, dueno, CLAVE).andExpect(status().isOk());
    }

    @Test
    void pagarSinEstarSuspendidoNoCierraSesiones() throws Exception {
        UUID gimnasio = crearGimnasio();
        Cuenta dueno = conClave(gimnasio, "ROLE_ADMIN");
        conCobroHasta(gimnasio, HOY.minusDays(3));

        pagar(gimnasio, 1);

        personal(dueno).andExpect(status().isOk());
    }

    @Test
    void unSuspendidoNoAfectaAOtroGimnasioNiALaPlataforma() throws Exception {
        UUID suspendido = gimnasioSuspendidoPorPago();
        UUID otro = crearGimnasio();
        Cuenta dueno = conClave(otro, "ROLE_ADMIN");

        personal(dueno).andExpect(status().isOk());
        entrar(otro, dueno, CLAVE).andExpect(status().isOk());
        pedir(get("/api/plataforma/gimnasios"), plataforma.token()).andExpect(status().isOk());
        List<UUID> activos = tenantLookupService.listarGimnasiosActivos();
        assertThat(activos).contains(otro).doesNotContain(suspendido, Gimnasio.PLATAFORMA_ID);
    }

    @Test
    void noSeGeneraUnEnlaceQueNoServiria() throws Exception {
        UUID gimnasio = gimnasioSuspendidoPorPago();
        Cuenta dueno = conClave(gimnasio, "ROLE_ADMIN");

        pedir(post(ruta(gimnasio, "/administradores/" + dueno.id() + "/enlace-acceso")), plataforma.token())
                .andExpect(status().isConflict());

        pagar(gimnasio, 1);
        pedir(post(ruta(gimnasio, "/administradores/" + dueno.id() + "/enlace-acceso")), plataforma.token())
                .andExpect(status().isOk());
    }

    // --- El aviso del dueño ---

    @ParameterizedTest(name = "a {0} días: avisa {1}, {2}")
    @CsvSource({"8, false,", "7, true, POR_VENCER", "0, true, POR_VENCER", "-3, true, VENCIDO"})
    void elDuenoVeElAvisoDesdeSieteDiasAntes(int faltan, boolean avisa, String estado) throws Exception {
        UUID gimnasio = crearGimnasio();
        LocalDate vence = HOY.plusDays(faltan);
        conCobroHasta(gimnasio, vence);

        JsonNode aviso = json(pedir(get("/api/suscripcion/aviso"), crearCuenta(gimnasio, "ROLE_ADMIN").token()).andExpect(status().isOk()));

        assertThat(aviso.propertyNames()).containsExactlyInAnyOrder("avisar", "estado", "enPrueba", "venceEl", "diasRestantes", "seSuspendeEl");
        assertThat(aviso.get("avisar").asBoolean()).isEqualTo(avisa);
        if (avisa) {
            assertThat(aviso.get("estado").asString()).isEqualTo(estado);
            assertThat(aviso.get("venceEl").asString()).isEqualTo(vence.toString());
            assertThat(aviso.get("diasRestantes").asInt()).isEqualTo(faltan);
            assertThat(aviso.get("seSuspendeEl").asString()).isEqualTo(vence.plusDays(4).toString());
            assertThat(aviso.get("enPrueba").asBoolean()).isFalse();
        } else {
            assertThat(aviso.get("estado").isNull()).isTrue();
            assertThat(aviso.get("venceEl").isNull()).isTrue();
        }
    }

    @Test
    void sinCobroNoHayAvisoYNadieMasQueElDuenoLoVe() throws Exception {
        UUID gimnasio = crearGimnasio();
        pedir(get("/api/suscripcion/aviso"), crearCuenta(gimnasio, "ROLE_ADMIN").token()).andExpect(status().isOk())
                .andExpect(jsonPath("$.avisar").value(false));

        conCobroHasta(gimnasio, HOY.plusDays(2));
        for (String rol : List.of("ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR", "ROLE_SOCIO")) {
            pedir(get("/api/suscripcion/aviso"), crearCuenta(gimnasio, rol).token()).andExpect(status().isForbidden());
        }
        pedir(get("/api/suscripcion/aviso"), plataforma.token()).andExpect(status().isForbidden());
        // El de otro gimnasio ve el suyo.
        pedir(get("/api/suscripcion/aviso"), crearCuenta(crearGimnasio(), "ROLE_ADMIN").token())
                .andExpect(jsonPath("$.avisar").value(false));
    }

    private static void sinHablarDePagos(ResultActions respuesta) throws Exception {
        respuesta.andExpect(jsonPath("$.codigo").value("GIMNASIO_NO_DISPONIBLE"));
        for (String palabra : List.of("pag", "suscrip", "renov", "renue", "venci", "cobro", "prueba")) {
            respuesta.andExpect(jsonPath("$.detail").value(not(containsStringIgnoringCase(palabra))));
        }
    }

    private ResultActions google(UUID gimnasio, String credencial) throws Exception {
        return conSlug(post("/api/auth/google").header("X-Requested-With", "XMLHttpRequest")
                .content("{\"credential\":\"" + credencial + "\"}"), gimnasio);
    }

    private ResultActions conSlug(MockHttpServletRequestBuilder peticion, UUID gimnasio) throws Exception {
        return mvc.perform(peticion.header("X-Gimnasio-Slug", "gym-" + gimnasio).header("Accept", PROBLEMA)
                .header("X-Forwarded-For", "ip-" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON));
    }

    private ResultActions personal(Cuenta cuenta) throws Exception {
        return pedir(get("/api/personal"), cuenta.token());
    }

    private void suspenderAMano(UUID gimnasio) throws Exception {
        pedir(patch(ruta(gimnasio, "/estado")).content("{\"activo\":false}"), plataforma.token()).andExpect(status().isOk());
    }

    private static String cuerpo(ResultActions respuesta) throws Exception {
        return respuesta.andReturn().getResponse().getContentAsString();
    }
}
