package ni.edu.uam.GimnasioAPI.util;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

import static org.junit.jupiter.api.Assertions.assertEquals;

class FechaNegocioTest {

    @AfterEach
    void restablecer() {
        FechaNegocio.restablecer();
    }

    @Test
    void porDefectoUsaLaHoraDeManagua() {
        // Sin APP_ZONA_HORARIA en el entorno de pruebas.
        if (System.getenv("APP_ZONA_HORARIA") == null) {
            assertEquals(ZoneId.of("America/Managua"), FechaNegocio.zonaConfigurada());
        }
    }

    @Test
    void despuesDeLasSeisDeLaTardeSigueSiendoElMismoDiaEnElGimnasio() {
        // 23:30 en Managua = 05:30 UTC del día siguiente.
        FechaNegocio.usarReloj(Clock.fixed(Instant.parse("2026-12-15T05:30:00Z"), ZoneId.of("America/Managua")));

        assertEquals(LocalDate.of(2026, 12, 14), FechaNegocio.hoy());
    }
}
