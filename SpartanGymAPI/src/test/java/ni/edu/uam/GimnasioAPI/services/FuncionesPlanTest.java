package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.PlanSinFuncionException;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Cada función de la app se abre solo con un plan vigente que la incluya. */
class FuncionesPlanTest {

    private static final UUID SOCIO = UUID.randomUUID();
    private final MembresiaSocioRepository membresias = mock(MembresiaSocioRepository.class);
    private final FuncionesPlan funciones = new FuncionesPlan(membresias);

    private void conPlan(boolean comidas, boolean foto, LocalDate vence) {
        TipoMembresia tipo = new TipoMembresia();
        tipo.setIncluyeComidas(comidas);
        tipo.setIncluyeFotoFisico(foto);
        MembresiaSocio membresia = new MembresiaSocio();
        membresia.setTipoMembresia(tipo);
        membresia.setFechaVencimiento(vence);
        when(membresias.findFirstBySocioUsuarioIdAndEstado(SOCIO, "Activa")).thenReturn(Optional.of(membresia));
    }

    @Test
    void cadaFuncionVaPorSeparado() {
        conPlan(true, false, FechaNegocio.hoy().plusDays(5));

        assertThat(funciones.comidas(SOCIO)).isTrue();
        assertThat(funciones.fotoFisico(SOCIO)).isFalse();
        assertThatCode(() -> funciones.exigirComidas(SOCIO)).doesNotThrowAnyException();
        assertThatThrownBy(() -> funciones.exigirFotoFisico(SOCIO))
                .isInstanceOf(PlanSinFuncionException.class).hasMessageContaining("solo con tus medidas");
    }

    @Test
    void elUltimoDiaTodaviaCuentaYDespuesSeCierra() {
        conPlan(true, true, FechaNegocio.hoy());
        assertThat(funciones.comidas(SOCIO)).isTrue();

        conPlan(true, true, FechaNegocio.hoy().minusDays(1));
        assertThat(funciones.comidas(SOCIO)).isFalse();
        assertThat(funciones.fotoFisico(SOCIO)).isFalse();
    }

    @Test
    void sinMembresiaTodoQuedaCerrado() {
        when(membresias.findFirstBySocioUsuarioIdAndEstado(SOCIO, "Activa")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> funciones.exigirComidas(SOCIO)).isInstanceOf(PlanSinFuncionException.class);
    }
}
