package ni.edu.uam.GimnasioAPI.security;

import ni.edu.uam.GimnasioAPI.services.ComidaService;
import ni.edu.uam.GimnasioAPI.services.ObjetivoFisicoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Comidas y objetivo son datos de salud. El socio entra a lo suyo; el entrenador solo ve el
 * objetivo de socios de su sucursal; la administración no ve ninguno de los dos.
 */
@SpringBootTest
class AccesoComidasYObjetivoTest {

    @Autowired private WebApplicationContext contexto;
    @MockitoBean private ComidaService comidaService;
    @MockitoBean private ObjetivoFisicoService objetivoService;
    @MockitoBean(name = "alcanceSucursal") private AlcanceSucursal alcanceSucursal;

    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @Test
    void sinSesionNoEntra() throws Exception {
        mvc.perform(get("/api/comidas/dia")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/objetivo-fisico").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void elSocioEntraYNadaSeGuardaEnCache() throws Exception {
        mvc.perform(get("/api/comidas/dia")).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")));
        mvc.perform(get("/api/objetivo-fisico")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void elSocioNoUsaLaVistaDelEntrenador() throws Exception {
        mvc.perform(get("/api/entrenador/socios/" + UUID.randomUUID() + "/objetivo-fisico")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@ejemplo.com", roles = "ADMIN")
    void laAdministracionNoLeeDatosDeSalud() throws Exception {
        mvc.perform(get("/api/comidas/dia")).andExpect(status().isForbidden());
        mvc.perform(get("/api/entrenador/socios/" + UUID.randomUUID() + "/objetivo-fisico")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "entrenador@ejemplo.com", roles = "ENTRENADOR")
    void elEntrenadorVeElObjetivoSoloDeSociosDeSuSucursalYNoLasComidas() throws Exception {
        UUID suyo = UUID.randomUUID();
        UUID ajeno = UUID.randomUUID();
        when(alcanceSucursal.puedeAtenderSocio(any(), eq(suyo))).thenReturn(true);
        when(alcanceSucursal.puedeAtenderSocio(any(), eq(ajeno))).thenReturn(false);
        mvc.perform(get("/api/entrenador/socios/" + suyo + "/objetivo-fisico")).andExpect(status().isOk());
        mvc.perform(get("/api/entrenador/socios/" + ajeno + "/objetivo-fisico")).andExpect(status().isForbidden());
        mvc.perform(get("/api/comidas/dia")).andExpect(status().isForbidden());
    }
}
