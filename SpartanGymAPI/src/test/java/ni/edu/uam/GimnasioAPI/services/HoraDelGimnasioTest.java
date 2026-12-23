package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.ControlBiometricoResponse;
import ni.edu.uam.GimnasioAPI.dto.ProgresoSemana;
import ni.edu.uam.GimnasioAPI.models.ControlBiometrico;
import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Rutina;
import ni.edu.uam.GimnasioAPI.models.Socio;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Lo guardado a las 8 p. m. de Managua sale con ese día, esté el servidor en la zona que esté. */
class HoraDelGimnasioTest {

    private static final LocalDateTime GUARDADO = LocalDateTime.of(2027, 3, 10, 20, 0)
            .atZone(ZoneId.of("America/Managua"))
            .withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();

    @Test
    void elPesoDeProgresoSaleConLaHoraDelGimnasio() {
        ControlBiometrico control = new ControlBiometrico();
        control.setSocio(new Socio());
        control.setFechaRegistro(GUARDADO);

        assertThat(String.valueOf(ControlBiometricoResponse.desde(control).getFechaRegistro()))
                .isEqualTo("2027-03-10T20:00-06:00");
    }

    @Test
    void laFechaDeAsignacionDeUnaRutinaSaleConLaHoraDelGimnasio() {
        Rutina rutina = new Rutina();
        rutina.setSocio(new Socio());
        rutina.setEntrenador(new Personal());
        rutina.setFechaAsignacion(GUARDADO);

        Object fecha = new RutinaResponseMapper()
                .mapear(rutina, new ProgresoSemana(0, 0, 0, Set.of())).get("fechaAsignacion");

        assertThat(String.valueOf(fecha)).isEqualTo("2027-03-10T20:00-06:00");
    }
}
