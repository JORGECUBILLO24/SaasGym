package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SerieRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReglasSerieTest {

    private static SerieRequest serie(Integer numero, String peso, Integer repeticiones, Integer revision, Instant realizada) {
        return new SerieRequest(UUID.randomUUID(), 25L, numero, peso == null ? null : new BigDecimal(peso),
                repeticiones, realizada, revision, false);
    }

    private static boolean conPeso(String peso) {
        return ReglasSerie.problema(serie(1, peso, 10, 1, Instant.EPOCH)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"-1,false", "-0.001,false", "0,true", "0.5,true", "1000,true", "1000.00,true", "1000.01,false", "1001,false"})
    void elPesoVaDeCeroAMil(String peso, boolean valido) {
        assertThat(conPeso(peso)).isEqualTo(valido);
    }

    @ParameterizedTest
    @CsvSource({"0,false", "1,true", "500,true", "501,false"})
    void lasRepeticionesVanDeUnoAQuinientos(int repeticiones, boolean valido) {
        assertThat(ReglasSerie.problema(serie(1, "40", repeticiones, 1, Instant.EPOCH)).isEmpty()).isEqualTo(valido);
    }

    @ParameterizedTest
    @CsvSource({"0,false", "1,true", "50,true", "51,false"})
    void elNumeroVaDeUnoACincuenta(int numero, boolean valido) {
        assertThat(ReglasSerie.problema(serie(numero, "40", 10, 1, Instant.EPOCH)).isEmpty()).isEqualTo(valido);
    }

    @Test
    void loQueFaltaSeRechazaConSuMotivo() {
        Instant hora = Instant.EPOCH;
        assertThat(ReglasSerie.problema(serie(null, "40", 10, 1, hora))).contains("El número de serie va de 1 a 50.");
        assertThat(ReglasSerie.problema(serie(1, null, 10, 1, hora))).contains("El peso va de 0 a 1000 kg.");
        assertThat(ReglasSerie.problema(serie(1, "40", null, 1, hora))).contains("Las repeticiones van de 1 a 500.");
        assertThat(ReglasSerie.problema(serie(1, "40", 10, 0, hora))).contains("La revisión empieza en 1.");
        assertThat(ReglasSerie.problema(serie(1, "40", 10, 1, null))).contains("La serie no trae una hora válida.");
        assertThat(ReglasSerie.problema(serie(1, "40", 10, 1, Instant.MAX))).contains("La serie no trae una hora válida.");
    }

    @ParameterizedTest
    @CsvSource({"20.411657,20.41", "20.415,20.42", "40,40.00", "0,0.00"})
    void elPesoSeRedondeaADosDecimalesDeMitadHaciaArriba(String enviado, String guardado) {
        assertThat(ReglasSerie.redondear(new BigDecimal(enviado))).isEqualTo(new BigDecimal(guardado));
    }

    @ParameterizedTest
    @ValueSource(strings = {"1e999999999", "1e-999999999", "-1e999999999"})
    @Timeout(5)
    void unExponenteGiganteSeRechazaSinIntentarRedondearlo(String peso) {
        assertThat(conPeso(peso)).isFalse();
    }
}
