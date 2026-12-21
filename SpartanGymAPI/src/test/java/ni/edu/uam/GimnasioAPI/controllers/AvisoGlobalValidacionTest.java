package ni.edu.uam.GimnasioAPI.controllers;

import ni.edu.uam.GimnasioAPI.dto.MensajeGlobalRequest;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.services.NotificacionService;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Un aviso sin mensaje (o más largo que la tabla) no se publica ni se envía por correo. */
class AvisoGlobalValidacionTest {

    private final NotificacionService servicio = mock(NotificacionService.class);
    private final NotificacionController controller = new NotificacionController(servicio, mock(NotificacionRepository.class));

    private static MensajeGlobalRequest aviso(String titulo, String mensaje) {
        MensajeGlobalRequest r = new MensajeGlobalRequest();
        r.setTitulo(titulo);
        r.setMensaje(mensaje);
        return r;
    }

    @Test
    void sinMensajeNoSePublicaNada() {
        assertThatThrownBy(() -> controller.crearGlobal(new MensajeGlobalRequest()))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("mensaje");
        assertThatThrownBy(() -> controller.crearGlobal(aviso("Hola", "   ")))
                .isInstanceOf(ReglaNegocioException.class);
        verifyNoInteractions(servicio);
    }

    @Test
    void textosMasLargosQueLaTablaSeRechazanConClaridad() {
        assertThatThrownBy(() -> controller.crearGlobal(aviso("Hola", "x".repeat(501))))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("500");
        assertThatThrownBy(() -> controller.crearGlobal(aviso("t".repeat(121), "Mensaje")))
                .isInstanceOf(ReglaNegocioException.class);
        verifyNoInteractions(servicio);
    }
}
