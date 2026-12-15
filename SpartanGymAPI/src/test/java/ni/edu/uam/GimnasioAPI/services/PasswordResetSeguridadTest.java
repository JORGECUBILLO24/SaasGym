package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.PasswordResetToken;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PasswordResetTokenRepository;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** Los huecos que tenía la recuperación de contraseña, cerrados uno por uno. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class PasswordResetSeguridadTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PasswordResetTokenRepository tokenRepository;
    @Mock private SocioRepository socioRepository;
    @Mock private PersonalRepository personalRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private NotificacionService notificacionService;
    @Mock private AlcanceSucursal alcanceSucursal;
    @Mock private GimnasioRepository gimnasioRepository;

    @InjectMocks
    private PasswordResetService servicio;

    private static final String TOKEN = "token-de-prueba-suficientemente-largo";

    @BeforeEach
    void preparar() {
        ReflectionTestUtils.setField(servicio, "resetPasswordUrl", "https://gym.example/restablecer-contrasena");
        ReflectionTestUtils.setField(servicio, "expirationMinutes", 30L);
        when(tokenRepository.save(any(PasswordResetToken.class))).thenAnswer(inv -> inv.getArgument(0));
        when(tokenRepository.findByUsuarioIdAndUsadoFalse(any())).thenReturn(List.of());
        when(passwordEncoder.encode(anyString())).thenReturn("hash-nuevo");
    }

    private Usuario usuario(int authVersion, boolean activo) {
        Usuario u = new Usuario();
        u.setId(UUID.randomUUID());
        u.setGimnasioId(UUID.randomUUID());
        u.setEmail("socio@ejemplo.com");
        u.setActivo(activo);
        u.setAuthVersion(authVersion);
        return u;
    }

    private PasswordResetToken tokenPara(Usuario u, Integer versionAlEmitir) throws Exception {
        PasswordResetToken t = new PasswordResetToken();
        t.setUsuario(u);
        t.setAuthVersion(versionAlEmitir);
        t.setFechaExpiracion(LocalDateTime.now().plusMinutes(10));
        String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(TOKEN.getBytes(StandardCharsets.UTF_8)));
        when(tokenRepository.findByTokenHashForUpdate(hash)).thenReturn(Optional.of(t));
        return t;
    }

    @Test
    void elEnlaceDelCorreoIndicaElGimnasio() {
        Usuario u = usuario(0, true);
        Gimnasio gimnasio = new Gimnasio();
        gimnasio.setSlug("gym-norte");
        when(usuarioRepository.findByEmailIgnoreCase("socio@ejemplo.com")).thenReturn(Optional.of(u));
        when(gimnasioRepository.findById(u.getGimnasioId())).thenReturn(Optional.of(gimnasio));

        servicio.solicitarRestablecimiento("  Socio@Ejemplo.com ");

        ArgumentCaptor<String> enlace = ArgumentCaptor.forClass(String.class);
        verify(notificacionService).enviarCorreoRecuperacionPassword(any(), anyString(), anyString(), enlace.capture(), anyLong());
        assertTrue(enlace.getValue().startsWith("https://gym.example/restablecer-contrasena?token="));
        assertTrue(enlace.getValue().endsWith("&gimnasio=gym-norte"), enlace.getValue());
    }

    @Test
    void elEnlaceGuardaLaVersionDeSesionDelMomento() {
        Usuario u = usuario(4, true);
        when(usuarioRepository.findByEmailIgnoreCase("socio@ejemplo.com")).thenReturn(Optional.of(u));

        servicio.solicitarRestablecimiento("socio@ejemplo.com");

        ArgumentCaptor<PasswordResetToken> guardado = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(tokenRepository).save(guardado.capture());
        assertEquals(4, guardado.getValue().getAuthVersion());
    }

    @Test
    void siLaCuentaCambioDeCorreoOContrasena_elEnlaceViejoNoSirve() throws Exception {
        Usuario u = usuario(5, true);          // la versión subió (cambio de correo) después...
        PasswordResetToken t = tokenPara(u, 4); // ...de emitir el enlace

        ReglaNegocioException e = assertThrows(ReglaNegocioException.class,
                () -> servicio.restablecerPassword(TOKEN, "OtraClaveSegura9"));

        assertTrue(e.getMessage().contains("no es válido"));
        assertTrue(t.getUsado(), "el enlace queda quemado");
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void unaCuentaDesactivadaNoPuedeRestablecer() throws Exception {
        Usuario u = usuario(0, false);
        tokenPara(u, 0);

        assertThrows(ReglaNegocioException.class, () -> servicio.restablecerPassword(TOKEN, "OtraClaveSegura9"));
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void conLaMismaVersion_cambiaLaContrasenaYCierraLasSesiones() throws Exception {
        Usuario u = usuario(2, true);
        PasswordResetToken t = tokenPara(u, 2);

        servicio.restablecerPassword(TOKEN, "OtraClaveSegura9");

        assertEquals("hash-nuevo", u.getPasswordHash());
        assertEquals(3, u.getAuthVersion(), "las sesiones abiertas se cierran");
        assertTrue(t.getUsado());
    }

    @Test
    void enlacesEmitidosAntesDeLaMigracion_siguenSirviendoHastaVencer() throws Exception {
        Usuario u = usuario(7, true);
        tokenPara(u, null);

        assertDoesNotThrow(() -> servicio.restablecerPassword(TOKEN, "OtraClaveSegura9"));
    }

    @Test
    void contrasenaDemasiadoLarga_esUnErrorDeValidacionNoUn500() throws Exception {
        Usuario u = usuario(0, true);
        tokenPara(u, 0);
        String larga = "ñ".repeat(40); // 80 bytes en UTF-8

        ReglaNegocioException e = assertThrows(ReglaNegocioException.class, () -> servicio.restablecerPassword(TOKEN, larga));
        assertTrue(e.getMessage().contains("demasiado larga"));
    }
}
