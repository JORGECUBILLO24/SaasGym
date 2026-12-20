package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ValidadorConfiguracionTest {

    private static String pngReal() throws Exception {
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), "png", salida);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(salida.toByteArray());
    }

    @Test
    void aceptaImagenReal_https_rutaDeLaApiYVacio() throws Exception {
        Map<String, Object> config = Map.of(
                "logoPrincipal", pngReal(),
                "logoAcceso", "https://cdn.migimnasio.com/logo.png",
                "fondoLogin", "/imagenes/fondo_login.webp",
                "appLogo", "",
                "accentColor", "#e10613",
                "gymName", "Spartan Gym");
        assertDoesNotThrow(() -> ValidadorConfiguracion.validar(config, Map.of()));
    }

    @Test
    void rechazaSvgConScript_httpYJavascriptEnLogos() {
        String svg = "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString("<svg onload=alert(1)/>".getBytes());
        for (String malo : List.of(svg, "http://otro-sitio.com/logo.png", "javascript:alert(1)", "https://usuario:clave@sitio.com/a.png")) {
            assertThrows(ReglaNegocioException.class,
                    () -> ValidadorConfiguracion.validar(Map.of("logoPrincipal", malo), Map.of()), malo);
        }
    }

    @Test
    void elColorDebeSerHex() {
        assertThrows(ReglaNegocioException.class,
                () -> ValidadorConfiguracion.validar(Map.of("accentColor", "red;background:url(x)"), Map.of()));
    }

    @Test
    void rechazaTextosEnormesYClavesRaras() {
        assertThrows(ReglaNegocioException.class,
                () -> ValidadorConfiguracion.validar(Map.of("gymName", "x".repeat(501)), Map.of()));
        assertThrows(ReglaNegocioException.class,
                () -> ValidadorConfiguracion.validar(Map.of("<script>", "x"), Map.of()));
    }

    @Test
    void unValorViejoQueNoCambiaNoSeRevisa() {
        // Configuraciones guardadas antes de esta validación siguen pudiendo guardarse.
        Map<String, Object> actual = new HashMap<>(Map.of("fondoLogin", "http://viejo.com/fondo.png"));
        Map<String, Object> nueva = new HashMap<>(actual);
        nueva.put("gymName", "Nuevo nombre");
        assertDoesNotThrow(() -> ValidadorConfiguracion.validar(nueva, actual));
    }
}
