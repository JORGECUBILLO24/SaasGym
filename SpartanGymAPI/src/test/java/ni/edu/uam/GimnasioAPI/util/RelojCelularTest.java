package ni.edu.uam.GimnasioAPI.util;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class RelojCelularTest {

    private static final Instant AHORA = Instant.parse("2026-12-22T02:41:07Z");
    private static final Instant SERIE = Instant.parse("2026-12-22T01:58:00Z");

    @Test
    void cuatroMinutosDeDiferenciaNoSeCorrigen() {
        // Es lo que puede tardar la API en despertar con el envío ya hecho.
        assertThat(RelojCelular.de(AHORA.minus(Duration.ofMinutes(4)), AHORA).corregir(SERIE)).isEqualTo(SERIE);
    }

    @Test
    void quinceMinutosJustosNoSeCorrigenYUnSegundoMasSi() {
        Duration limite = Duration.ofMinutes(15);
        assertThat(RelojCelular.de(AHORA.minus(limite), AHORA).corregir(SERIE)).isEqualTo(SERIE);
        Duration pasado = limite.plusSeconds(1);
        assertThat(RelojCelular.de(AHORA.minus(pasado), AHORA).corregir(SERIE)).isEqualTo(SERIE.plus(pasado));
    }

    @Test
    void unDiaDeDiferenciaSeCorrigeHaciaLosDosLados() {
        Duration dia = Duration.ofDays(1);
        assertThat(RelojCelular.de(AHORA.plus(dia), AHORA).corregir(SERIE.plus(dia))).isEqualTo(SERIE);
        assertThat(RelojCelular.de(AHORA.minus(dia), AHORA).corregir(SERIE.minus(dia))).isEqualTo(SERIE);
    }

    @Test
    void nadaQuedaEnElFuturo() {
        // Diez minutos adelantado: no se corrige, pero tampoco se guarda una hora que no ha llegado.
        Instant adelantado = AHORA.plus(Duration.ofMinutes(10));
        assertThat(RelojCelular.de(adelantado, AHORA).corregir(adelantado)).isEqualTo(AHORA);
        // Se anotó con el reloj adelantado un día y se envió con el reloj ya arreglado.
        assertThat(RelojCelular.de(AHORA, AHORA).corregir(SERIE.plus(Duration.ofDays(1)))).isEqualTo(AHORA);
    }

    @Test
    void unaFechaImposibleNoEsValida() {
        assertThat(RelojCelular.esValido(null)).isFalse();
        assertThat(RelojCelular.esValido(Instant.MAX)).isFalse();
        assertThat(RelojCelular.esValido(Instant.MIN)).isFalse();
        assertThat(RelojCelular.esValido(Instant.EPOCH)).isTrue();
        assertThat(RelojCelular.esValido(AHORA)).isTrue();
    }
}
