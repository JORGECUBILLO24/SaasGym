package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class EstadoAccesoSocioTest {

    private static MembresiaSocio membresiaQueVence(LocalDate fecha) {
        MembresiaSocio membresia = new MembresiaSocio();
        membresia.setEstado("Activa");
        membresia.setFechaVencimiento(fecha);
        return membresia;
    }

    @Test
    void sinMembresiaVigenteNoSeMuestraActivoAunqueLaColumnaDigaActivo() {
        assertThat(EstadoAccesoSocio.visible("Activo", null, true)).isEqualTo("Inactivo");
    }

    @Test
    void membresiaVencidaQueElProcesoNocturnoAunNoCerroSeMuestraInactivo() {
        assertThat(EstadoAccesoSocio.visible("Activo", membresiaQueVence(FechaNegocio.hoy().minusDays(1)), true))
                .isEqualTo("Inactivo");
    }

    @Test
    void membresiaVigenteSeMuestraActivoAunqueLaColumnaEsteDesfasada() {
        assertThat(EstadoAccesoSocio.visible("Inactivo", membresiaQueVence(FechaNegocio.hoy()), true))
                .isEqualTo("Activo");
    }

    @Test
    void laSuspensionAdministrativaSiempreSeRespeta() {
        assertThat(EstadoAccesoSocio.visible("Suspendido", membresiaQueVence(FechaNegocio.hoy().plusDays(10)), true))
                .isEqualTo("Suspendido");
    }

    @Test
    void elSocioQueNuncaPagoQuedaPendienteDeSuPrimerPago() {
        assertThat(EstadoAccesoSocio.visible("Inactivo", null, false)).isEqualTo("Pendiente de primer pago");
    }

    @Test
    void laSuspensionTambienAplicaAQuienNuncaPago() {
        assertThat(EstadoAccesoSocio.visible("Suspendido", null, false)).isEqualTo("Suspendido");
    }
}
