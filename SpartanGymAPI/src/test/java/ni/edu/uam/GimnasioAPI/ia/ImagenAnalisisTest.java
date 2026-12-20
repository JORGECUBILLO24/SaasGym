package ni.edu.uam.GimnasioAPI.ia;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Solo pasan a la IA imágenes reales y de tamaño razonable; nunca terminan en un log. */
class ImagenAnalisisTest {

    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F'};
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0};

    private static String dataUrl(String tipo, byte[] bytes) {
        return "data:" + tipo + ";base64," + Base64.getEncoder().encodeToString(bytes);
    }

    @Test
    void aceptaJpegYPngReales() {
        assertThat(ImagenAnalisis.desdeDataUrl(dataUrl("image/jpeg", JPEG)).tipo()).isEqualTo("image/jpeg");
        assertThat(ImagenAnalisis.desdeDataUrl(dataUrl("image/png", PNG)).bytes()).isEqualTo(PNG);
    }

    @Test
    void rechazaUnArchivoQueNoEsImagenAunqueDigaQueLoEs() {
        assertThatThrownBy(() -> ImagenAnalisis.desdeDataUrl(dataUrl("image/jpeg", "%PDF-1.7 hola".getBytes())))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("no es una imagen");
    }

    @Test
    void rechazaTiposNoPermitidosYFormatosRotos() {
        assertThatThrownBy(() -> ImagenAnalisis.desdeDataUrl(dataUrl("image/gif", JPEG)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("JPG, PNG o WebP");
        assertThatThrownBy(() -> ImagenAnalisis.desdeDataUrl("https://otro-sitio.test/foto.jpg"))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> ImagenAnalisis.desdeDataUrl("data:image/jpeg;base64,@@no-es-base64@@"))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> ImagenAnalisis.desdeDataUrl(null))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("Falta la foto");
    }

    @Test
    void rechazaFotosDeMasDeCuatroMegas() {
        byte[] grande = new byte[ImagenAnalisis.MAXIMO_BYTES + 1];
        System.arraycopy(JPEG, 0, grande, 0, JPEG.length);

        assertThatThrownBy(() -> ImagenAnalisis.desdeDataUrl(dataUrl("image/jpeg", grande)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("demasiado grande");
    }

    @Test
    void toStringNoMuestraElContenido() {
        ImagenAnalisis imagen = ImagenAnalisis.desdeDataUrl(dataUrl("image/jpeg", JPEG));

        assertThat(imagen.toString()).isEqualTo("ImagenAnalisis[image/jpeg, 8 bytes]");
    }
}
