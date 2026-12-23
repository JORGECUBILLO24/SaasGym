package ni.edu.uam.GimnasioAPI.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** La app carga las animaciones con un cargador de imágenes que no envía el JWT. */
@SpringBootTest
class AnimacionesEjerciciosTest {

    @Autowired private WebApplicationContext contexto;
    private MockMvc mvc;

    @BeforeEach
    void preparar() {
        mvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();
    }

    @Test
    void laAnimacionYSuImagenFijaSeSirvenSinToken() throws Exception {
        for (String ruta : new String[]{"/animaciones/0009.webp", "/animaciones/fijas/0009.webp"}) {
            mvc.perform(get(ruta)).andExpect(status().isOk()).andExpect(content().contentType("image/webp"));
        }
    }

    @Test
    void losGifSinLicenciaYaNoEstan() throws Exception {
        mvc.perform(get("/gifs/0009.gif")).andExpect(status().is4xxClientError());
        assertThat(new ClassPathResource("static/gifs").exists()).isFalse();
    }

    /** Ni un ejercicio con la imagen rota, ni un archivo que nadie usa. */
    @Test
    void cadaRutaDelCatalogoTieneSuAnimacionYSuImagenFija() throws IOException {
        String catalogo = new ClassPathResource("data/ejercicios.json").getContentAsString(StandardCharsets.UTF_8);
        Set<String> pedidas = Pattern.compile("/animaciones/([0-9]{4}\\.webp)").matcher(catalogo).results()
                .map(r -> r.group(1)).collect(Collectors.toCollection(TreeSet::new));

        assertThat(pedidas).isNotEmpty();
        assertThat(archivos("static/animaciones/*.webp")).isEqualTo(pedidas);
        assertThat(archivos("static/animaciones/fijas/*.webp")).isEqualTo(pedidas);
        assertThat(new ClassPathResource("static/animaciones/LICENSE-CC0.txt").exists()).isTrue();
    }

    private static Set<String> archivos(String patron) throws IOException {
        return Arrays.stream(new PathMatchingResourcePatternResolver().getResources("classpath:" + patron))
                .map(r -> r.getFilename()).collect(Collectors.toCollection(TreeSet::new));
    }
}
