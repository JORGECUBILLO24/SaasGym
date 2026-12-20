package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.AuthResponse;
import ni.edu.uam.GimnasioAPI.exceptions.NoAutenticadoException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Google: entra quien tenga en Google el mismo correo verificado que su cuenta del gimnasio. */
class GoogleLoginServiceTest {

    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final AuthService authService = mock(AuthService.class);

    private static Jwt identidad(String sub, String correo) {
        return Jwt.withTokenValue("token").header("alg", "RS256")
                .subject(sub).claim("email", correo)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(600))
                .build();
    }

    private static Usuario cuenta(String correo, boolean activa) {
        Usuario u = new Usuario();
        u.setEmail(correo);
        u.setActivo(activa);
        return u;
    }

    private GoogleLoginService servicio(Jwt jwt, String vinculaciones) {
        JwtDecoder decoder = token -> jwt;
        return new GoogleLoginService(usuarios, authService, decoder, vinculaciones);
    }

    @Test
    void entraConElCorreoVerificadoDeGoogleSiTieneCuentaEnElGimnasio() {
        Usuario socio = cuenta("ana@gmail.com", true);
        when(usuarios.findByEmailIgnoreCase("ana@gmail.com")).thenReturn(Optional.of(socio));
        AuthResponse sesion = AuthResponse.builder().email("ana@gmail.com").build();
        when(authService.iniciarSesion(socio)).thenReturn(sesion);

        assertThat(servicio(identidad("123", "ana@gmail.com"), "").login("credencial")).isSameAs(sesion);
    }

    @Test
    void entrarConGoogleConfirmaUnCorreoPendiente() {
        Usuario pendiente = cuenta("leo@gmail.com", true);
        pendiente.setCorreoVerificado(false);
        when(usuarios.findByEmailIgnoreCase("leo@gmail.com")).thenReturn(Optional.of(pendiente));
        when(usuarios.save(pendiente)).thenReturn(pendiente);

        servicio(identidad("9", "leo@gmail.com"), "").login("c");

        assertThat(pendiente.getCorreoVerificado()).isTrue();
        verify(usuarios).save(pendiente);
        verify(authService).iniciarSesion(pendiente);
    }

    @Test
    void unaVinculacionManualNoConfirmaOtroCorreo() {
        Usuario pendiente = cuenta("caja@gimnasio.com", true);
        pendiente.setCorreoVerificado(false);
        when(usuarios.findByEmailIgnoreCase("caja@gimnasio.com")).thenReturn(Optional.of(pendiente));

        servicio(identidad("sub-caja", "personal@gmail.com"), "sub-caja=caja@gimnasio.com").login("c");

        assertThat(pendiente.getCorreoVerificado()).isFalse();
        verify(usuarios, never()).save(any());
    }

    @Test
    void sinCuentaOConLaCuentaDesactivadaNoEntra() {
        when(usuarios.findByEmailIgnoreCase("otro@gmail.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> servicio(identidad("1", "otro@gmail.com"), "").login("c"))
                .isInstanceOf(NoAutenticadoException.class)
                .hasMessageContaining("otro@gmail.com");

        when(usuarios.findByEmailIgnoreCase("baja@gmail.com")).thenReturn(Optional.of(cuenta("baja@gmail.com", false)));
        assertThatThrownBy(() -> servicio(identidad("2", "baja@gmail.com"), "").login("c"))
                .isInstanceOf(NoAutenticadoException.class);
        verify(authService, never()).iniciarSesion(any());
    }

    @Test
    void unaVinculacionManualLlevaALaCuentaIndicada() {
        Usuario admin = cuenta("admin@gimnasio.com", true);
        when(usuarios.findByEmailIgnoreCase("admin@gimnasio.com")).thenReturn(Optional.of(admin));

        servicio(identidad("sub-admin", "personal@gmail.com"), "sub-admin=admin@gimnasio.com").login("c");

        verify(authService).iniciarSesion(admin);
    }

    @Test
    void sinConfiguracionOConUnTokenInvalidoNoEntra() {
        assertThatThrownBy(() -> new GoogleLoginService(usuarios, authService, (JwtDecoder) null, "").login("c"))
                .hasMessageContaining("no está disponible");

        JwtDecoder rechaza = token -> { throw new BadJwtException("firma"); };
        assertThatThrownBy(() -> new GoogleLoginService(usuarios, authService, rechaza, "").login("c"))
                .hasMessageContaining("No se pudo verificar");
    }

    @Test
    void elDecodificadorSoloSeArmaConAlMenosUnCliente() {
        assertThat(GoogleLoginService.decodificadorGoogle("")).isNull();
        assertThat(GoogleLoginService.decodificadorGoogle(" , ")).isNull();
        assertThat(GoogleLoginService.decodificadorGoogle("web.apps.googleusercontent.com,android.apps.googleusercontent.com")).isNotNull();
    }
}
