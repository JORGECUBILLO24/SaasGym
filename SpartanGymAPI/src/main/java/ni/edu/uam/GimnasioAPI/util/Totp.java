package ni.edu.uam.GimnasioAPI.util;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Instant;

/** Los códigos de 6 dígitos de Google Authenticator y parecidos (RFC 6238: SHA-1, 30 segundos). */
public final class Totp {

    private static final String ALFABETO = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final int SEGUNDOS = 30;

    private Totp() {
    }

    public static long paso(Instant momento) {
        return momento.getEpochSecond() / SEGUNDOS;
    }

    public static String codigo(byte[] secreto, long paso) {
        try {
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(secreto, "HmacSHA1"));
            byte[] hash = mac.doFinal(ByteBuffer.allocate(Long.BYTES).putLong(paso).array());
            int inicio = hash[hash.length - 1] & 0xf;
            int numero = ByteBuffer.wrap(hash, inicio, Integer.BYTES).getInt() & 0x7fffffff;
            return String.format("%06d", numero % 1_000_000);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo calcular el código", e);
        }
    }

    /**
     * Acepta el paso anterior y el siguiente, por los relojes desajustados.
     *
     * @param ultimoUsado los pasos hasta este ya no sirven
     * @return el paso al que corresponde el código, o -1
     */
    public static long pasoQueCoincide(byte[] secreto, String codigo, long pasoActual, long ultimoUsado) {
        for (long paso = pasoActual - 1; paso <= pasoActual + 1; paso++) {
            if (paso > ultimoUsado && MessageDigest.isEqual(
                    codigo(secreto, paso).getBytes(StandardCharsets.UTF_8), codigo.getBytes(StandardCharsets.UTF_8))) {
                return paso;
            }
        }
        return -1;
    }

    public static String base32(byte[] datos) {
        StringBuilder texto = new StringBuilder();
        int acumulado = 0;
        int bits = 0;
        for (byte dato : datos) {
            acumulado = (acumulado << 8) | (dato & 0xff);
            bits += 8;
            while (bits >= 5) {
                bits -= 5;
                texto.append(ALFABETO.charAt((acumulado >> bits) & 31));
            }
            acumulado &= (1 << bits) - 1;
        }
        if (bits > 0) {
            texto.append(ALFABETO.charAt((acumulado << (5 - bits)) & 31));
        }
        return texto.toString();
    }

    public static byte[] deBase32(String texto) {
        ByteBuffer datos = ByteBuffer.allocate(texto.length() * 5 / 8);
        int acumulado = 0;
        int bits = 0;
        for (char letra : texto.toCharArray()) {
            acumulado = (acumulado << 5) | ALFABETO.indexOf(letra);
            bits += 5;
            if (bits >= 8) {
                bits -= 8;
                datos.put((byte) (acumulado >> bits));
                acumulado &= (1 << bits) - 1;
            }
        }
        return datos.array();
    }
}
