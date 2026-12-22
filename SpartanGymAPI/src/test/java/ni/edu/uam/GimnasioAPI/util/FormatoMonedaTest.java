package ni.edu.uam.GimnasioAPI.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/** Los montos de los reportes, los PDF y los avisos salen de aquí. */
class FormatoMonedaTest {

    private static String formato(String monto, String moneda) {
        return FormatoMoneda.formato(monto == null ? null : new BigDecimal(monto), moneda);
    }

    @Test
    void losPositivosLlevanElSimboloDelante() {
        assertThat(formato("1234.5", "USD")).isEqualTo("US$ 1,234.50");
        assertThat(formato("1234.5", "NIO")).isEqualTo("C$ 1,234.50");
        assertThat(formato(null, "NIO")).isEqualTo("C$ 0.00");
    }

    @Test
    void enLosNegativosElSignoVaDelanteDelSimbolo() {
        assertThat(formato("-165", "USD")).isEqualTo("- US$ 165.00");
        assertThat(formato("-1234.5", "NIO")).isEqualTo("- C$ 1,234.50");
        assertThat(formato("-0.005", "USD")).isEqualTo("- US$ 0.01");
    }

    @Test
    void loQueRedondeaACeroNoLlevaSigno() {
        assertThat(formato("-0.001", "USD")).isEqualTo("US$ 0.00");
    }
}
