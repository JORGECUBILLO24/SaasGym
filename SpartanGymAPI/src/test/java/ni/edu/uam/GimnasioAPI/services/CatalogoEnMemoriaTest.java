package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.models.Ejercicio;
import ni.edu.uam.GimnasioAPI.models.GrupoMuscular;
import ni.edu.uam.GimnasioAPI.repositories.EjercicioRepository;
import ni.edu.uam.GimnasioAPI.repositories.GrupoMuscularRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** La biblioteca es la misma para todos y casi no cambia: no se lee de la base en cada búsqueda. */
class CatalogoEnMemoriaTest {

    private final EjercicioRepository ejercicios = mock(EjercicioRepository.class);
    private final GrupoMuscularRepository grupos = mock(GrupoMuscularRepository.class);
    private final CatalogoService catalogo = new CatalogoService(grupos, ejercicios);

    @Test
    void variasBusquedasLeenUnaVezYUnEjercicioNuevoSeVeEnseguida() {
        ReflectionTestUtils.setField(catalogo, "segundosEnMemoria", 600L);
        GrupoMuscular pecho = new GrupoMuscular();
        pecho.setId(1);
        pecho.setNombre("Pecho");
        when(grupos.findById(1)).thenReturn(Optional.of(pecho));
        when(ejercicios.save(any())).thenAnswer(llamada -> llamada.getArgument(0));
        when(ejercicios.findAll()).thenReturn(List.of(ejercicio("Press", pecho)));

        assertThat(catalogo.buscarEjercicios("press", null, null, null, 10)).hasSize(1);
        catalogo.buscarEjercicios("press", null, null, null, 10);
        catalogo.obtenerTodosLosEjercicios();
        verify(ejercicios, times(1)).findAll();

        catalogo.crearEjercicio(ejercicio("Fondos", pecho));
        when(ejercicios.findAll()).thenReturn(List.of(ejercicio("Press", pecho), ejercicio("Fondos", pecho)));
        assertThat(catalogo.buscarEjercicios("fondos", null, null, null, 10)).hasSize(1);
    }

    private static Ejercicio ejercicio(String nombre, GrupoMuscular grupo) {
        Ejercicio ejercicio = new Ejercicio();
        ejercicio.setNombre(nombre);
        ejercicio.setGrupoMuscular(grupo);
        return ejercicio;
    }
}
