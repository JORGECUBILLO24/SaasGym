package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.util.Descuento.Tipo;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class DescuentoTest {

    private static final LocalDate HOY = LocalDate.of(2027, 3, 10);

    @Test
    void unPorcentajeSeRedondeaAlCentavoYUnMontoNoPasaDelPrecio() {
        assertThat(rebaja(Tipo.PORCENTAJE, "15", "33.33")).isEqualByComparingTo("5.00");
        assertThat(rebaja(Tipo.PORCENTAJE, "12.5", "10.10")).isEqualByComparingTo("1.26");
        assertThat(rebaja(Tipo.PORCENTAJE, "100", "30")).isEqualByComparingTo("30");
        assertThat(rebaja(Tipo.MONTO, "5", "30")).isEqualByComparingTo("5");
        assertThat(rebaja(Tipo.MONTO, "50", "30")).isEqualByComparingTo("30");
    }

    @Test
    void valeHastaSuUltimoDia() {
        Descuento descuento = new Descuento("Marzo", Tipo.PORCENTAJE, new BigDecimal("50"), HOY);
        assertThat(Descuento.aplicar(BigDecimal.TEN, descuento, HOY)).isEqualByComparingTo("5");
        assertThat(Descuento.aplicar(BigDecimal.TEN, descuento, HOY.plusDays(1))).isEqualByComparingTo("10");
        assertThat(Descuento.aplicar(BigDecimal.TEN, null, HOY)).isEqualByComparingTo("10");
    }

    @Test
    void losMesesCuentanDesdeQueTerminaLoQueYaTiene() {
        assertThat(Descuento.hasta(3, HOY.plusDays(20), HOY)).isEqualTo(HOY.plusDays(20).plusMonths(3));
        assertThat(Descuento.hasta(3, null, HOY)).isEqualTo(HOY.plusMonths(3));
        assertThat(Descuento.hasta(3, HOY.minusDays(40), HOY)).isEqualTo(HOY.plusMonths(3));
        assertThat(Descuento.hasta(null, HOY, HOY)).isNull();
    }

    private static BigDecimal rebaja(Tipo tipo, String valor, String subtotal) {
        return new Descuento("Prueba", tipo, new BigDecimal(valor), null).rebaja(new BigDecimal(subtotal));
    }
}
