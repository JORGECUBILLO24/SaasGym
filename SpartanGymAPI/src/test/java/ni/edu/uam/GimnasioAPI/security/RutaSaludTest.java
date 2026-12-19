package ni.edu.uam.GimnasioAPI.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Render revisa la API con un GET sin sesión ni gimnasio. Si esa ruta no responde 2xx, Render
 * da por fallido el despliegue aunque la API haya arrancado bien y sigue sirviendo la versión vieja.
 */
@SpringBootTest
class RutaSaludTest {

    @Autowired private WebApplicationContext contexto;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @Test
    void respondeOkSinSesionNiGimnasio() throws Exception {
        mvc.perform(get("/api/salud"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("ok"))
                .andExpect(header().string("Cache-Control", "no-store"));
    }

    @Test
    void laConfiguracionSigueExigiendoElGimnasio() throws Exception {
        // La ruta de salud no abre nada más: los datos de un gimnasio siguen pidiendo su slug.
        mvc.perform(get("/api/configuracion")).andExpect(status().isBadRequest());
    }

    @Test
    void soloAceptaGet() throws Exception {
        mvc.perform(post("/api/salud")).andExpect(status().isUnauthorized());
    }
}
