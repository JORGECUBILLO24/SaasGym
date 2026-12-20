package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.CodigoVerificacionCorreo;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.CodigoVerificacionCorreoRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Cuenta nueva: el correo se confirma con un código de 6 dígitos antes de poder entrar. */
class VerificacionCorreoServiceTest {

    private final CodigoVerificacionCorreoRepository codigos = mock(CodigoVerificacionCorreoRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final NotificacionService notificaciones = mock(NotificacionService.class);
    private final VerificacionCorreoService servicio =
            new VerificacionCorreoService(codigos, usuarios, mock(SocioRepository.class), notificaciones);
    private final Map<UUID, CodigoVerificacionCorreo> guardados = new HashMap<>();
    private Instant ahora = Instant.parse("2026-12-20T15:00:00Z");
    private Usuario usuario;

    @BeforeEach
    void preparar() {
        usuario = new Usuario();
        usuario.setId(UUID.randomUUID());
        usuario.setGimnasioId(UUID.randomUUID());
        usuario.setEmail("nuevo@gmail.com");
        usuario.setActivo(true);
        usuario.setCorreoVerificado(false);
        when(usuarios.findByEmailIgnoreCase("nuevo@gmail.com")).thenReturn(Optional.of(usuario));
        when(codigos.findById(any())).thenAnswer(i -> Optional.ofNullable(guardados.get(i.<UUID>getArgument(0))));
        when(codigos.save(any())).thenAnswer(i -> {
            CodigoVerificacionCorreo c = i.getArgument(0);
            guardados.put(c.getUsuarioId(), c);
            return c;
        });
        doAnswer(i -> guardados.remove(i.<CodigoVerificacionCorreo>getArgument(0).getUsuarioId()))
                .when(codigos).delete(any());
        reloj();
    }

    private void reloj() {
        servicio.usarReloj(Clock.fixed(ahora, ZoneId.of("UTC")));
    }

    private String enviar() {
        servicio.enviarCodigo(usuario);
        ArgumentCaptor<String> codigo = ArgumentCaptor.forClass(String.class);
        verify(notificaciones, atLeastOnce()).enviarCodigoVerificacion(any(), eq("nuevo@gmail.com"), any(), codigo.capture(), anyInt());
        return codigo.getValue();
    }

    @Test
    void guardaSoloElHashYElCodigoCorrectoVerificaLaCuenta() {
        String codigo = enviar();

        assertThat(codigo).matches("\\d{6}");
        assertThat(guardados.get(usuario.getId()).getCodigoHash()).doesNotContain(codigo).hasSize(64);

        Usuario verificado = servicio.verificar("Nuevo@Gmail.com ", codigo);

        assertThat(verificado.getCorreoVerificado()).isTrue();
        assertThat(guardados).isEmpty();
        verify(notificaciones).enviarCorreoBienvenida(any(), eq("nuevo@gmail.com"), any());
    }

    @Test
    void codigoIncorrectoCuentaIntentosYBloqueaAlQuinto() {
        String codigo = enviar();
        String otro = codigo.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < VerificacionCorreoService.MAXIMO_INTENTOS; i++) {
            assertThatThrownBy(() -> servicio.verificar("nuevo@gmail.com", otro)).isInstanceOf(ReglaNegocioException.class);
        }
        // Ni el código correcto sirve tras agotar los intentos.
        assertThatThrownBy(() -> servicio.verificar("nuevo@gmail.com", codigo))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("demasiados intentos");
        assertThat(usuario.getCorreoVerificado()).isFalse();
    }

    @Test
    void elCodigoVence() {
        String codigo = enviar();
        ahora = ahora.plusSeconds(VerificacionCorreoService.MINUTOS_VIGENCIA * 60L + 1);
        reloj();

        assertThatThrownBy(() -> servicio.verificar("nuevo@gmail.com", codigo))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("venció");
        assertThat(usuario.getCorreoVerificado()).isFalse();
    }

    @Test
    void correoDesconocidoOYaVerificadoNoRevelaNada() {
        assertThatThrownBy(() -> servicio.verificar("nadie@gmail.com", "123456"))
                .isInstanceOf(ReglaNegocioException.class).hasMessage(VerificacionCorreoService.CODIGO_INVALIDO);

        usuario.setCorreoVerificado(true);
        assertThatThrownBy(() -> servicio.verificar("nuevo@gmail.com", "123456"))
                .isInstanceOf(ReglaNegocioException.class).hasMessage(VerificacionCorreoService.CODIGO_INVALIDO);
    }

    @Test
    void reenviarRespetaLaEsperaYNoHaceNadaConCorreosAjenos() {
        enviar();
        servicio.reenviar("nuevo@gmail.com");
        servicio.reenviar("nadie@gmail.com");
        verify(notificaciones, times(1)).enviarCodigoVerificacion(any(), any(), any(), any(), anyInt());

        ahora = ahora.plusSeconds(VerificacionCorreoService.SEGUNDOS_ENTRE_ENVIOS);
        reloj();
        servicio.reenviar("nuevo@gmail.com");
        verify(notificaciones, times(2)).enviarCodigoVerificacion(any(), any(), any(), any(), anyInt());
    }

    @Test
    void elFormatoDelCodigoSeValidaAntesDeBuscarLaCuenta() {
        assertThatThrownBy(() -> servicio.verificar("nuevo@gmail.com", "12a456"))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("6 dígitos");
        verifyNoInteractions(codigos);
    }
}
