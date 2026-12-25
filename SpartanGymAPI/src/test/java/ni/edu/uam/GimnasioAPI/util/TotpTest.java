package ni.edu.uam.GimnasioAPI.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class TotpTest {

    /** El secreto y los tiempos de los ejemplos del RFC 6238 (con los 6 últimos dígitos de cada código). */
    private static final byte[] SECRETO = "12345678901234567890".getBytes(StandardCharsets.US_ASCII);

    @Test
    void daLosCodigosDelEstandar() {
        assertThat(Totp.codigo(SECRETO, Totp.paso(Instant.ofEpochSecond(59)))).isEqualTo("287082");
        assertThat(Totp.codigo(SECRETO, Totp.paso(Instant.ofEpochSecond(1111111109)))).isEqualTo("081804");
        assertThat(Totp.codigo(SECRETO, Totp.paso(Instant.ofEpochSecond(1234567890)))).isEqualTo("005924");
    }

    @Test
    void aceptaUnPasoDeDesfaseYNoMas() {
        long paso = Totp.paso(Instant.ofEpochSecond(1234567890));
        String codigo = Totp.codigo(SECRETO, paso);

        assertThat(Totp.pasoQueCoincide(SECRETO, codigo, paso, 0)).isEqualTo(paso);
        assertThat(Totp.pasoQueCoincide(SECRETO, codigo, paso + 1, 0)).isEqualTo(paso);
        assertThat(Totp.pasoQueCoincide(SECRETO, codigo, paso + 2, 0)).isEqualTo(-1);
    }

    @Test
    void unCodigoYaUsadoNoSirveOtraVez() {
        long paso = Totp.paso(Instant.ofEpochSecond(1234567890));
        assertThat(Totp.pasoQueCoincide(SECRETO, Totp.codigo(SECRETO, paso), paso, paso)).isEqualTo(-1);
    }

    @Test
    void elSecretoSeEscribeEnBase32() {
        assertThat(Totp.base32(SECRETO)).isEqualTo("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ");
    }
}
