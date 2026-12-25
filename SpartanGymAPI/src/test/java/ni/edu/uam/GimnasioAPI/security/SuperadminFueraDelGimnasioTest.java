package ni.edu.uam.GimnasioAPI.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * La frontera entre la plataforma y los gimnasios. Se recorren los endpoints que Spring tiene
 * registrados, no una lista escrita a mano: uno nuevo queda cubierto sin que nadie se acuerde.
 */
@SpringBootTest
class SuperadminFueraDelGimnasioTest {

    /** Lo que ve cualquiera sin iniciar sesión. */
    private static final Set<String> PUBLICOS = Set.of(
            "GET /api/configuracion", "GET /api/sucursales/disponibles", "GET /api/gimnasio-publico", "GET /api/gimnasio-publico/fotos",
            "GET /api/salud", "GET /api/producto");

    @Autowired private WebApplicationContext contexto;
    @Autowired @Qualifier("requestMappingHandlerMapping") private RequestMappingHandlerMapping rutas;

    private MockMvc mvc;

    private record Endpoint(HttpMethod metodo, String ruta, HandlerMethod controlador) {
        String nombre() {
            return metodo + " " + ruta;
        }

        boolean dePlataforma() {
            return ruta.startsWith("/api/plataforma/");
        }
    }

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @Test
    void ningunEndpointDeGimnasioAdmiteAlSuperadmin() {
        List<Endpoint> deGimnasio = deGimnasio();
        // Si el recorrido dejara de encontrar endpoints, esta prueba pasaría sin probar nada.
        assertThat(deGimnasio).hasSizeGreaterThan(80);

        List<String> abiertos = new ArrayList<>();
        for (Endpoint endpoint : deGimnasio) {
            int estado = pedir(endpoint, "SUPERADMIN");
            // Las puertas y los otros sistemas entran con una clave: una cuenta, sea cual sea, ni se mira.
            boolean conClave = endpoint.ruta().startsWith("/api/puerta/") || endpoint.ruta().startsWith("/api/v1/");
            if (estado != (conClave ? 401 : 403)) {
                abiertos.add(endpoint.nombre() + " -> " + estado);
            }
        }

        assertThat(abiertos).isEmpty();
    }

    @Test
    void loQueTodaviaNoExisteTampocoLoAdmite() {
        assertThat(pedir(new Endpoint(HttpMethod.GET, "/api/lo-que-venga", null), "SUPERADMIN")).isEqualTo(403);
        assertThat(pedir(new Endpoint(HttpMethod.POST, "/api/gimnasios/registro", null), "SUPERADMIN")).isEqualTo(403);
    }

    @Test
    void ningunPreAuthorizeNombraAlSuperadmin() {
        assertThat(deGimnasio())
                .filteredOn(endpoint -> permisos(endpoint.controlador()).anyMatch(regla -> regla.contains("SUPERADMIN")))
                .extracting(Endpoint::nombre)
                .isEmpty();
    }

    @Test
    void losDemasRolesNoEntranAPlataforma() {
        List<Endpoint> dePlataforma = todos().stream().filter(Endpoint::dePlataforma).toList();
        assertThat(dePlataforma).hasSizeGreaterThanOrEqualTo(5);

        List<String> abiertos = new ArrayList<>();
        for (Endpoint endpoint : dePlataforma) {
            for (String rol : List.of("ADMIN", "RECEPCIONISTA", "ENTRENADOR", "SOCIO")) {
                int estado = pedir(endpoint, rol);
                if (estado != 403) {
                    abiertos.add(rol + " " + endpoint.nombre() + " -> " + estado);
                }
            }
            int sinSesion = pedir(endpoint, null);
            if (sinSesion != 401) {
                abiertos.add("sin sesión " + endpoint.nombre() + " -> " + sinSesion);
            }
        }

        assertThat(abiertos).isEmpty();
    }

    private List<Endpoint> deGimnasio() {
        return todos().stream()
                .filter(endpoint -> !endpoint.dePlataforma())
                .filter(endpoint -> !endpoint.ruta().startsWith("/api/auth/") && !endpoint.ruta().equals("/error"))
                .filter(endpoint -> !PUBLICOS.contains(endpoint.nombre()))
                .toList();
    }

    private List<Endpoint> todos() {
        List<Endpoint> encontrados = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> registro : rutas.getHandlerMethods().entrySet()) {
            Set<RequestMethod> metodos = registro.getKey().getMethodsCondition().getMethods();
            for (String ruta : registro.getKey().getPatternValues()) {
                for (RequestMethod metodo : metodos.isEmpty() ? Set.of(RequestMethod.GET) : metodos) {
                    encontrados.add(new Endpoint(metodo.asHttpMethod(), ruta, registro.getValue()));
                }
            }
        }
        return encontrados;
    }

    private static Stream<String> permisos(HandlerMethod controlador) {
        return Stream.of(controlador.getMethod(), controlador.getBeanType())
                .map(elemento -> AnnotatedElementUtils.findMergedAnnotation(elemento, PreAuthorize.class))
                .filter(java.util.Objects::nonNull)
                .map(PreAuthorize::value);
    }

    /** El estado de la respuesta; un error sin manejar cuenta como 500: la petición pasó la puerta. */
    private int pedir(Endpoint endpoint, String rol) {
        String ruta = endpoint.ruta().replaceAll("\\{[^}]+}", UUID.randomUUID().toString());
        var peticion = request(endpoint.metodo(), ruta).contentType(MediaType.APPLICATION_JSON).content("{}");
        if (rol != null) {
            peticion.with(user("quien.pide@ejemplo.test").roles(rol));
        }
        try {
            return mvc.perform(peticion).andReturn().getResponse().getStatus();
        } catch (Exception e) {
            return 500;
        }
    }
}
