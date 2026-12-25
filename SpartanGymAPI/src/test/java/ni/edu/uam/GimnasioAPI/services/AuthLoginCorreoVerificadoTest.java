package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.LoginRequest;
import ni.edu.uam.GimnasioAPI.exceptions.CorreoNoVerificadoException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.*;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Una cuenta creada por la propia persona no entra hasta confirmar su correo con el código. */
class AuthLoginCorreoVerificadoTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final AuthenticationManager autenticador = mock(AuthenticationManager.class);
    private final JwtService jwt = mock(JwtService.class);
    private final AuthService servicio = new AuthService(usuarios, mock(SocioRepository.class), mock(SucursalRepository.class),
            mock(RolRepository.class), mock(PasswordEncoder.class), jwt,
            autenticador, mock(NotificacionService.class), mock(TenantLookupService.class),
            mock(PersonalRepository.class), mock(VerificacionCorreoService.class),
            mock(LimitesPlanService.class), mock(SegundoFactorService.class));

    private static LoginRequest login(String email) {
        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword("Clave-segura-123");
        return request;
    }

    @Test
    void conLaContrasenaCorrectaPeroSinVerificarPideElCodigo() {
        Usuario pendiente = new Usuario();
        pendiente.setId(UUID.randomUUID());
        pendiente.setEmail("nuevo@gmail.com");
        pendiente.setActivo(true);
        pendiente.setCorreoVerificado(false);
        when(usuarios.findByEmailIgnoreCase("nuevo@gmail.com")).thenReturn(Optional.of(pendiente));

        assertThatThrownBy(() -> servicio.login(login("nuevo@gmail.com")))
                .isInstanceOf(CorreoNoVerificadoException.class);
        verifyNoInteractions(jwt);
    }

    @Test
    void conLaContrasenaIncorrectaNoRevelaQueLaCuentaEstaPendiente() {
        when(autenticador.authenticate(any())).thenThrow(new BadCredentialsException("mal"));

        assertThatThrownBy(() -> servicio.login(login("nuevo@gmail.com")))
                .isInstanceOf(BadCredentialsException.class);
        verifyNoInteractions(usuarios);
    }
}
