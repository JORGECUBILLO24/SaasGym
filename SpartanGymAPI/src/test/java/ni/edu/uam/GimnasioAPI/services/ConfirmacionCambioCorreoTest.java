package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.DemasiadosIntentosException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.LimitadorIntentos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ConfirmacionCambioCorreoTest {

    private static final String CORREO = "ana@ejemplo.com";
    private static final String CLAVE_CONTADOR = "cambiar-password:" + CORREO;

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final LimitadorIntentos limitador = mock(LimitadorIntentos.class);
    private final ConfirmacionCambioCorreo confirmacion = new ConfirmacionCambioCorreo(usuarios, encoder, limitador);

    @BeforeEach
    void preparar() {
        Usuario usuario = new Usuario();
        usuario.setEmail(CORREO);
        usuario.setPasswordHash("hash");
        when(usuarios.findByEmailIgnoreCase(CORREO)).thenReturn(Optional.of(usuario));
        when(encoder.matches("ClaveBuena1!", "hash")).thenReturn(true);
    }

    @Test
    void siElCorreoNoCambiaNoPideNadaNiTocaElContador() {
        confirmacion.exigir(CORREO, " Ana@Ejemplo.COM ", null);
        confirmacion.exigir(CORREO, null, null);
        confirmacion.exigir(CORREO, "  ", null);

        verifyNoInteractions(usuarios, encoder, limitador);
    }

    @Test
    void sinContrasenaDaUnMensajeClaroYNoCuentaComoIntento() {
        for (String ausente : new String[]{null, "", "   "}) {
            assertThatThrownBy(() -> confirmacion.exigir(CORREO, "nueva@ejemplo.com", ausente))
                    .isInstanceOf(ReglaNegocioException.class)
                    .hasMessageContaining("contraseña actual")
                    .hasMessageContaining("actualiza la aplicación");
        }
        verifyNoInteractions(limitador);
    }

    @Test
    void contrasenaMalaCuentaElFallo() {
        assertThatThrownBy(() -> confirmacion.exigir(CORREO, "nueva@ejemplo.com", "otra-clave"))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessage("La contraseña actual no es correcta.");

        verify(limitador).registrar(CLAVE_CONTADOR, LimitadorIntentos.FALLOS_DE_PASSWORD);
        verify(limitador, never()).reiniciar(anyString());
    }

    @Test
    void unaContrasenaQueBcryptNoAdmiteEsSimplementeIncorrecta() {
        assertThatThrownBy(() -> confirmacion.exigir(CORREO, "nueva@ejemplo.com", "x".repeat(73)))
                .hasMessage("La contraseña actual no es correcta.");

        verifyNoInteractions(encoder);
    }

    @Test
    void contrasenaBuenaBorraLosFallos() {
        assertThatCode(() -> confirmacion.exigir(CORREO, "nueva@ejemplo.com", "ClaveBuena1!"))
                .doesNotThrowAnyException();

        verify(limitador).reiniciar(CLAVE_CONTADOR);
    }

    @Test
    void conElLimiteAgotadoNiSiquieraSeCompruebaLaContrasena() {
        doThrow(new DemasiadosIntentosException(60)).when(limitador)
                .verificar(CLAVE_CONTADOR, LimitadorIntentos.FALLOS_DE_PASSWORD);

        assertThatThrownBy(() -> confirmacion.exigir(CORREO, "nueva@ejemplo.com", "ClaveBuena1!"))
                .isInstanceOf(DemasiadosIntentosException.class);

        verifyNoInteractions(encoder);
    }
}
