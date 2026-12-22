package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PasswordResetTokenRepository;
import ni.edu.uam.GimnasioAPI.repositories.PlataformaRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** El enlace se manda por WhatsApp: si apunta a localhost o viaja sin cifrar, no le sirve a nadie. */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class EnlaceAccesoDireccionTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PasswordResetTokenRepository tokenRepository;
    @Mock private GimnasioRepository gimnasioRepository;
    @Mock private PlataformaRepository plataformaRepository;
    @Mock private TenantLookupService tenantLookupService;
    @Mock private Environment environment;

    @InjectMocks private PasswordResetService servicio;

    private final Usuario admin = new Usuario();

    @BeforeEach
    void preparar() {
        Gimnasio gimnasio = new Gimnasio();
        gimnasio.setId(UUID.randomUUID());
        gimnasio.setSlug("gym-norte");
        TenantContext.setTenant(gimnasio.getId());
        Rol rol = new Rol();
        rol.setNombre("ROLE_ADMIN");
        admin.setId(UUID.randomUUID());
        admin.setRol(rol);
        when(gimnasioRepository.bloquearPorId(gimnasio.getId())).thenReturn(Optional.of(gimnasio));
        when(usuarioRepository.findById(admin.getId())).thenReturn(Optional.of(admin));
        when(tokenRepository.findByUsuarioIdAndUsadoFalse(any())).thenReturn(List.of());
        ReflectionTestUtils.setField(servicio, "horasEnlaceAcceso", 24L);
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    private String emitir(boolean enLocal, String direccion) {
        when(environment.acceptsProfiles(any(Profiles.class))).thenReturn(enLocal);
        ReflectionTestUtils.setField(servicio, "resetPasswordUrl", direccion);
        return servicio.emitirEnlaceAcceso(admin.getId(), new Usuario()).enlace();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost:5173/restablecer-contrasena", "http://gym.example/restablecer-contrasena", ""})
    void enProduccionSoloHttps(String direccion) {
        assertThatThrownBy(() -> emitir(false, direccion))
                .isInstanceOf(ConflictoException.class)
                .hasMessageContaining("APP_WEB_RESET_PASSWORD_URL");

        assertThat(admin.getAuthVersion()).isZero();
        verifyNoInteractions(plataformaRepository, tokenRepository);
    }

    @Test
    void conHttpsLlevaElGimnasio() {
        assertThat(emitir(false, "https://gym.example/restablecer-contrasena"))
                .startsWith("https://gym.example/restablecer-contrasena?token=").endsWith("&gimnasio=gym-norte");
    }

    @Test
    void enLaMaquinaPropiaSirveLocalhost() {
        assertThat(emitir(true, "http://localhost:5173/restablecer-contrasena")).startsWith("http://localhost:5173/");
        assertThatThrownBy(() -> emitir(true, "http://gym.example/x")).isInstanceOf(ConflictoException.class);
    }
}
