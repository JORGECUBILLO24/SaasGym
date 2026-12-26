package ni.edu.uam.GimnasioAPI.util;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Base64;
import java.util.Map;

/** Dibuja un QR para quien no puede hacerlo, como la pantalla de una puerta. La web lo dibuja en el navegador. */
public final class DibujoQr {

    private static final Map<EncodeHintType, Object> AJUSTES =
            Map.of(EncodeHintType.MARGIN, 4, EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);

    private DibujoQr() {
    }

    /** Un píxel por punto: pesa menos de 1 KB y quien lo muestra lo agranda sin difuminarlo. */
    public static String enPng(String texto) {
        try {
            BitMatrix puntos = new QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, 0, 0, AJUSTES);
            BufferedImage imagen = new BufferedImage(puntos.getWidth(), puntos.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
            for (int y = 0; y < puntos.getHeight(); y++) {
                for (int x = 0; x < puntos.getWidth(); x++) {
                    imagen.setRGB(x, y, puntos.get(x, y) ? 0x000000 : 0xFFFFFF);
                }
            }
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            ImageIO.write(imagen, "png", png);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(png.toByteArray());
        } catch (WriterException e) {
            throw new IllegalArgumentException("Ese texto no cabe en un QR", e);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
