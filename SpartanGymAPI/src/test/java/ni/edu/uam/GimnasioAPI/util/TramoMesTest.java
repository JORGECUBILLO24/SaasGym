package ni.edu.uam.GimnasioAPI.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;

class TramoMesTest {

    private static final ZoneId MANAGUA = ZoneId.of("America/Managua");
    private TimeZone zonaOriginal;

    @BeforeEach
    void servidorEnUtc() {
        zonaOriginal = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        FechaNegocio.usarReloj(Clock.system(MANAGUA));
    }

    @AfterEach
    void restaurar() {
        TimeZone.setDefault(zonaOriginal);
        FechaNegocio.restablecer();
    }

    @Test
    void el21DeDiciembreSeComparaContraEl1Al21DeNoviembre() {
        TramoMes tramo = TramoMes.hasta(LocalDate.of(2026, 12, 21));

        assertThat(tramo.inicio()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(tramo.fin()).isEqualTo(LocalDate.of(2026, 12, 21));
        assertThat(tramo.inicioAnterior()).isEqualTo(LocalDate.of(2026, 11, 1));
        assertThat(tramo.finAnterior()).isEqualTo(LocalDate.of(2026, 11, 21));
    }

    @Test
    void el31DeMarzoSeComparaContraTodoFebrero_28o29Dias() {
        TramoMes comun = TramoMes.hasta(LocalDate.of(2027, 3, 31));
        assertThat(comun.inicioAnterior()).isEqualTo(LocalDate.of(2027, 2, 1));
        assertThat(comun.finAnterior()).isEqualTo(LocalDate.of(2027, 2, 28));

        TramoMes bisiesto = TramoMes.hasta(LocalDate.of(2028, 3, 31));
        assertThat(bisiesto.finAnterior()).isEqualTo(LocalDate.of(2028, 2, 29));
    }

    @Test
    void enEneroElMesAnteriorEsDiciembreDelAnoPasado() {
        TramoMes tramo = TramoMes.hasta(LocalDate.of(2027, 1, 15));

        assertThat(tramo.inicioAnterior()).isEqualTo(LocalDate.of(2026, 12, 1));
        assertThat(tramo.finAnterior()).isEqualTo(LocalDate.of(2026, 12, 15));
    }

    @Test
    void losLimitesSonMedianocheDelGimnasioEnLaHoraDelServidor() {
        TramoMes tramo = TramoMes.hasta(LocalDate.of(2026, 12, 21));

        // 00:00 de Managua (UTC-6) son las 06:00 en UTC, que es como guarda Render.
        assertThat(tramo.desdeEnServidor()).isEqualTo(LocalDateTime.of(2026, 12, 1, 6, 0));
        assertThat(tramo.hastaEnServidor()).isEqualTo(LocalDateTime.of(2026, 12, 22, 6, 0));
        assertThat(tramo.desdeAnteriorEnServidor()).isEqualTo(LocalDateTime.of(2026, 11, 1, 6, 0));
        assertThat(tramo.hastaAnteriorEnServidor()).isEqualTo(LocalDateTime.of(2026, 11, 22, 6, 0));
    }
}
