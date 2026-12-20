package ni.edu.uam.GimnasioAPI.controllers;

import ni.edu.uam.GimnasioAPI.dto.AuthResponse;
import ni.edu.uam.GimnasioAPI.dto.RegisterRequest;
import ni.edu.uam.GimnasioAPI.security.CookieSesion;
import ni.edu.uam.GimnasioAPI.security.LimitadorIntentos;
import ni.edu.uam.GimnasioAPI.services.AuthService;
import ni.edu.uam.GimnasioAPI.services.GoogleLoginService;
import ni.edu.uam.GimnasioAPI.services.PasswordResetService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Registrar un socio desde el panel no debe cambiar la sesión del empleado por la del socio. */
class AuthRegistroSesionPersonalTest {

    private final AuthService servicio = mock(AuthService.class);
    private final CookieSesion cookieSesion = mock(CookieSesion.class);
    private final AuthController controller = new AuthController(servicio, mock(PasswordResetService.class),
            mock(GoogleLoginService.class), mock(LimitadorIntentos.class), cookieSesion);
    private final MockHttpServletRequest peticionWeb = new MockHttpServletRequest();

    @BeforeEach
    void preparar() {
        peticionWeb.addHeader(CookieSesion.HEADER_WEB, "XMLHttpRequest");
        when(servicio.register(any(), anyBoolean())).thenReturn(AuthResponse.builder()
                .id("1").email("socio.nuevo@ejemplo.com").rol("ROLE_SOCIO").token("token-del-socio").build());
    }

    @AfterEach
    void limpiar() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void recepcionRegistraSocioSinPerderSuSesion() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "recepcion@ejemplo.com", null, List.of(new SimpleGrantedAuthority("ROLE_RECEPCIONISTA"))));

        AuthResponse respuesta = controller.register(new RegisterRequest(), peticionWeb, new MockHttpServletResponse()).getBody();

        verify(cookieSesion, never()).escribir(any(), anyString());
        assertThat(respuesta.getToken()).isNull();
        assertThat(respuesta.getEmail()).isEqualTo("socio.nuevo@ejemplo.com");
    }

    @Test
    void elAutoregistroNoAbreSesionHastaVerificarElCorreo() {
        when(servicio.register(any(), eq(true))).thenReturn(AuthResponse.builder()
                .id("1").email("socio.nuevo@ejemplo.com").rol("ROLE_SOCIO").verificacionPendiente(true).build());

        AuthResponse respuesta = controller.register(new RegisterRequest(), peticionWeb, new MockHttpServletResponse()).getBody();

        verify(servicio).register(any(), eq(true));
        verify(cookieSesion, never()).escribir(any(), anyString());
        assertThat(respuesta.getToken()).isNull();
        assertThat(respuesta.getVerificacionPendiente()).isTrue();
    }

    @Test
    void elPersonalRegistraSinPedirVerificacion() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                "recepcion@ejemplo.com", null, List.of(new SimpleGrantedAuthority("ROLE_RECEPCIONISTA"))));

        controller.register(new RegisterRequest(), peticionWeb, new MockHttpServletResponse());

        verify(servicio).register(any(), eq(false));
    }
}
