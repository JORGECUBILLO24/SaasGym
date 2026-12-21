package ni.edu.uam.GimnasioAPI.services;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class ReporteVariacionTest {

    @Test
    void calculaElCambioPorcentualContraElTramoAnterior() {
        assertThat(ReporteService.variacion(new BigDecimal("120"), new BigDecimal("100"))).isEqualTo(20.0);
        assertThat(ReporteService.variacion(new BigDecimal("75"), new BigDecimal("100"))).isEqualTo(-25.0);
        assertThat(ReporteService.variacion(BigDecimal.ZERO, new BigDecimal("80"))).isEqualTo(-100.0);
        assertThat(ReporteService.variacion(new BigDecimal("100"), new BigDecimal("30"))).isEqualTo(233.3);
    }

    @Test
    void sinIngresosEnElTramoAnteriorNoHayConQueComparar() {
        assertThat(ReporteService.variacion(new BigDecimal("50"), BigDecimal.ZERO)).isNull();
        assertThat(ReporteService.variacion(BigDecimal.ZERO, new BigDecimal("0.00"))).isNull();
    }
}
