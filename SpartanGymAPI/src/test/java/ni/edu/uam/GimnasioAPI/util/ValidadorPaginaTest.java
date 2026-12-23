package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto.Estilo;
import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto.Foto;
import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto.Mostrar;
import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto.Pagina;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Base64;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ValidadorPaginaTest {

    private static final String FOTO = "data:image/png;base64,"
            + "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==";

    private static Pagina con(String titulo, String whatsapp, String facebook, String instagram, String mapa, String foto, List<Foto> galeria) {
        return ValidadorPagina.validar(new Pagina(Estilo.DISCO, titulo, null, whatsapp, facebook, instagram, mapa, null, null, foto, galeria));
    }

    @Test
    void sinNadaQuedaTodoVacioYALaVista() {
        Pagina pagina = con(null, null, null, null, null, null, null);
        assertThat(pagina.titulo()).isEmpty();
        assertThat(pagina.fotoPrincipal()).isNull();
        assertThat(pagina.galeria()).isEmpty();
        assertThat(pagina.mostrar()).isEqualTo(new Mostrar(true, true, true, true, true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"<script>alert(1)</script>", "Hola <b>mundo</b>", "a > b"})
    void losTextosNoLlevanHtml(String texto) {
        assertThatThrownBy(() -> con(texto, null, null, null, null, null, null)).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> con(null, null, null, null, null, null, List.of(new Foto(texto, FOTO)))).isInstanceOf(ReglaNegocioException.class);
    }

    @ParameterizedTest
    @CsvSource({"8888-1111, 50588881111", "+505 8888 1111, 50588881111", "+1 (305) 555-0100, 13055550100"})
    void elWhatsappQuedaComoLoPideElEnlace(String escrito, String guardado) {
        assertThat(con(null, escrito, null, null, null, null, null).whatsapp()).isEqualTo(guardado);
    }

    @ParameterizedTest
    @ValueSource(strings = {"hola", "123", "8888-1111?text=x", "https://wa.me/1"})
    void unWhatsappQueNoEsUnNumeroNoPasa(String valor) {
        assertThatThrownBy(() -> con(null, valor, null, null, null, null, null)).isInstanceOf(ReglaNegocioException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://facebook.com/x", "javascript:alert(1)", "https://facebook.com.malo.com/x", "https://malo.com/facebook.com",
            "https://facebook.com@malo.com/", "data:text/html,x", "//facebook.com/x", "https://facebook.com/\"onclick"})
    void facebookSoloHttpsYDeFacebook(String valor) {
        assertThatThrownBy(() -> con(null, null, valor, null, null, null, null)).isInstanceOf(ReglaNegocioException.class);
    }

    @Test
    void elMapaSoloPorHttps() {
        assertThat(con(null, null, null, null, "https://maps.app.goo.gl/abc", null, null).mapa()).isEqualTo("https://maps.app.goo.gl/abc");
        assertThatThrownBy(() -> con(null, null, null, null, "http://maps.google.com/x", null, null)).isInstanceOf(ReglaNegocioException.class);
    }

    @Test
    void lasFotosSonArchivosDeVerdadYSinPasarseDePeso() {
        String svg = "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString("<svg/>".getBytes());
        String falsa = "data:image/png;base64," + Base64.getEncoder().encodeToString("no soy una imagen".getBytes());
        String enorme = "data:image/png;base64," + "A".repeat(900_000);
        for (String foto : List.of(svg, falsa, enorme, "https://otro.sitio/foto.jpg")) {
            assertThatThrownBy(() -> con(null, null, null, null, null, foto, null)).isInstanceOf(ReglaNegocioException.class);
            assertThatThrownBy(() -> con(null, null, null, null, null, null, List.of(new Foto("Pesas", foto)))).isInstanceOf(ReglaNegocioException.class);
        }
        assertThat(con(null, null, null, null, null, FOTO, List.of(new Foto("Pesas", FOTO))).galeria()).hasSize(1);
    }

    @Test
    void seisFotosComoMuchoYTodasConNombre() {
        assertThat(con(null, null, null, null, null, null, Collections.nCopies(6, new Foto("Pesas", FOTO))).galeria()).hasSize(6);
        assertThatThrownBy(() -> con(null, null, null, null, null, null, Collections.nCopies(7, new Foto("Pesas", FOTO)))).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> con(null, null, null, null, null, null, List.of(new Foto(" ", FOTO)))).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> con(null, null, null, null, null, null, List.of(new Foto("Pesas", null)))).isInstanceOf(ReglaNegocioException.class);
    }

    @Test
    void sinEstiloNoSePublica() {
        assertThatThrownBy(() -> ValidadorPagina.validar(null)).isInstanceOf(ReglaNegocioException.class);
    }
}
