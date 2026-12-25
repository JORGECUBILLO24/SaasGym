package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.AuthResponse;
import ni.edu.uam.GimnasioAPI.dto.LoginRequest;
import ni.edu.uam.GimnasioAPI.dto.RegisterRequest;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.*;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * APP_VERIFICAR_CORREO: con true (lo habitual) quien crea su cuenta confirma el correo con un
 * código; con false la cuenta nace verificada, no se pide código y no se envía ningún correo.
 */
class AuthRegistroVerificacionOpcionalTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final RolRepository roles = mock(RolRepository.class);
    private final PasswordEncoder codificador = mock(PasswordEncoder.class);
    private final JwtService jwt = mock(JwtService.class);
    private final NotificacionService notificaciones = mock(NotificacionService.class);
    private final VerificacionCorreoService verificacion = mock(VerificacionCorreoService.class);
    private final TenantLookupService tenantLookup = mock(TenantLookupService.class);
    private final AuthService servicio = new AuthService(usuarios, mock(SocioRepository.class),
            mock(SucursalRepository.class), roles, codificador, jwt, mock(AuthenticationManager.class),
            notificaciones, tenantLookup, mock(PersonalRepository.class), verificacion,
            mock(LimitesPlanService.class), mock(SegundoFactorService.class));

    @BeforeEach
    void preparar() {
        TenantContext.setTenant(UUID.randomUUID());
        Rol rol = new Rol();
        rol.setNombre("ROLE_SOCIO");
        when(roles.findByNombre("ROLE_SOCIO")).thenReturn(Optional.of(rol));
        when(codificador.encode(anyString())).thenReturn("hash");
        when(usuarios.save(any(Usuario.class))).thenAnswer(invocacion -> {
            Usuario guardado = invocacion.getArgument(0);
            guardado.setId(UUID.randomUUID());
            return guardado;
        });
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    private static RegisterRequest registro() {
        RegisterRequest request = new RegisterRequest();
        request.setEmail("nuevo@gmail.com");
        request.setPassword("Clave-segura-123");
        request.setNombres("Nuevo");
        request.setApellidos("Socio");
        return request;
    }

    private Usuario usuarioCreado() {
        ArgumentCaptor<Usuario> captor = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void conLaVerificacionActivaPideElCodigoYLaCuentaQuedaPendiente() {
        AuthResponse respuesta = servicio.register(registro(), true);

        Usuario creado = usuarioCreado();
        assertThat(creado.getCorreoVerificado()).isFalse();
        assertThat(respuesta.getVerificacionPendiente()).isTrue();
        verify(verificacion).enviarCodigo(creado);
    }

    @Test
    void conLaVerificacionApagadaLaCuentaNaceVerificadaYNoSeEnviaNada() {
        servicio.exigirVerificacionDeCorreo(false);

        AuthResponse respuesta = servicio.register(registro(), true);

        assertThat(usuarioCreado().getCorreoVerificado()).isTrue();
        assertThat(respuesta.getVerificacionPendiente()).isFalse();
        assertThat(respuesta.getToken()).isNull();
        verifyNoInteractions(verificacion);
        verifyNoInteractions(notificaciones);
    }

    @Test
    void conLaVerificacionApagadaLaCuentaNuevaEntraDeInmediato() {
        servicio.exigirVerificacionDeCorreo(false);
        servicio.register(registro(), true);
        Usuario creado = usuarioCreado();
        creado.setActivo(true);
        creado.setRol(roles.findByNombre("ROLE_SOCIO").orElseThrow());
        when(usuarios.findByEmailIgnoreCase("nuevo@gmail.com")).thenReturn(Optional.of(creado));
        when(jwt.generateToken(any(org.springframework.security.core.userdetails.UserDetails.class), nullable(UUID.class))).thenReturn("token");
        LoginRequest login = new LoginRequest();
        login.setEmail("nuevo@gmail.com");
        login.setPassword("Clave-segura-123");

        AuthResponse sesion = servicio.login(login);

        assertThat(sesion.getToken()).isEqualTo("token");
        verify(verificacion, never()).reenviar(anyString());
    }

    @Test
    void conLaVerificacionActivaLaCuentaNuevaNoEntraHastaConfirmar() {
        servicio.register(registro(), true);
        Usuario creado = usuarioCreado();
        when(usuarios.findByEmailIgnoreCase("nuevo@gmail.com")).thenReturn(Optional.of(creado));
        LoginRequest login = new LoginRequest();
        login.setEmail("nuevo@gmail.com");
        login.setPassword("Clave-segura-123");

        assertThatThrownBy(() -> servicio.login(login))
                .isInstanceOf(ni.edu.uam.GimnasioAPI.exceptions.CorreoNoVerificadoException.class);
    }
}
