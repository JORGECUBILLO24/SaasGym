package ni.edu.uam.GimnasioAPI.util;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.Base64;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

public class DibujoQrTest {

    private static final String INICIO = "data:image/png;base64,";

    @Test
    void loQueSeDibujaEsLoQueSeLee() throws Exception {
        String token = "GIMNASIO_VALIDACION_WEB|" + UUID.randomUUID() + "|" + UUID.randomUUID() + "|1798300000|" + "aB-_".repeat(11).substring(1);
        String dibujo = DibujoQr.enPng(token);
        assertThat(leer(dibujo)).isEqualTo(token);
        // Se manda cada minuto a cada puerta: tiene que pesar poco.
        assertThat(dibujo.length()).isLessThan(1500);
    }

    /** Lee el dibujo agrandado, como se ve en la pantalla. */
    public static String leer(String dibujo) throws Exception {
        assertThat(dibujo).startsWith(INICIO);
        BufferedImage imagen = ImageIO.read(new ByteArrayInputStream(Base64.getDecoder().decode(dibujo.substring(INICIO.length()))));
        int aumento = 6;
        int lado = imagen.getWidth() * aumento;
        int[] puntos = new int[lado * lado];
        for (int i = 0; i < puntos.length; i++) {
            puntos[i] = imagen.getRGB(i % lado / aumento, i / lado / aumento);
        }
        BinaryBitmap foto = new BinaryBitmap(new HybridBinarizer(new RGBLuminanceSource(lado, lado, puntos)));
        // Sin esta pista, el lector busca una foto con perspectiva y falla con 1 de cada 50 dibujos perfectos.
        return new QRCodeReader().decode(foto, Map.of(DecodeHintType.PURE_BARCODE, true)).getText();
    }
}
