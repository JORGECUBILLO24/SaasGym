package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.models.Ejercicio;
import ni.edu.uam.GimnasioAPI.models.GrupoMuscular;
import ni.edu.uam.GimnasioAPI.repositories.EjercicioRepository;
import ni.edu.uam.GimnasioAPI.repositories.GrupoMuscularRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** La biblioteca es común a todos los gimnasios: la animación de un ejercicio nuevo solo sale de la API. */
class CatalogoCrearEjercicioTest {

    private final GrupoMuscularRepository grupos = mock(GrupoMuscularRepository.class);
    private final EjercicioRepository ejercicios = mock(EjercicioRepository.class);
    private final CatalogoService servicio = new CatalogoService(grupos, ejercicios);

    private Ejercicio nuevo(String gifUrl) {
        GrupoMuscular grupo = new GrupoMuscular();
        grupo.setId(1);
        when(grupos.findById(1)).thenReturn(Optional.of(grupo));
        when(ejercicios.save(any())).thenAnswer(i -> i.getArgument(0));
        Ejercicio e = new Ejercicio();
        e.setNombre("Press inclinado");
        e.setGrupoMuscular(grupo);
        e.setGifUrl(gifUrl);
        return servicio.crearEjercicio(e);
    }

    @Test
    void unaAnimacionDeOtroSitioSeDescarta() {
        assertThat(nuevo("https://rastreo.example.com/pixel.gif").getGifUrl()).isNull();
        assertThat(nuevo("/animaciones/../application.properties").getGifUrl()).isNull();
    }

    @Test
    void unaAnimacionDeLaApiSeConserva() {
        assertThat(nuevo("/animaciones/0025.webp").getGifUrl()).isEqualTo("/animaciones/0025.webp");
    }
}
