package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.email.CorreoSaliente;
import ni.edu.uam.GimnasioAPI.email.EnviadorCorreo;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * Antiphishing: los correos tienen que poder distinguirse de una imitación. Cada correo dice qué
 * nunca se pide y cuál es el dominio oficial, los enlaces sensibles solo salen por https y el nombre
 * del gimnasio no puede hacerse pasar por otra dirección de correo.
 */
class NotificacionServiceAntiphishingTest {

    private static final UUID GIMNASIO = UUID.randomUUID();

    private final EnviadorCorreo enviador = mock(EnviadorCorreo.class);
    private final ConfiguracionAppService configuracion = mock(ConfiguracionAppService.class);
    private final Map<String, Object> config = new HashMap<>();
    private NotificacionService servicio;

    @BeforeEach
    void preparar() throws Exception {
        when(enviador.estaConfigurado()).thenReturn(true);
        when(enviador.enviarOGuardar(any())).thenCallRealMethod();
        when(enviador.remitente()).thenReturn("avisos@gimnasio.test");
        when(enviador.nombre()).thenReturn("Prueba");
        config.put("gymName", "Iron Norte");
        when(configuracion.obtener()).thenReturn(config);
        servicio = new NotificacionService(enviador, mock(NotificacionRepository.class),
                mock(UsuarioRepository.class), configuracion, new MockEnvironment());
        ReflectionTestUtils.setField(servicio, "urlWeb", "https://app.gimnasio.test/restablecer-contrasena");
    }

    private CorreoSaliente enviado() throws Exception {
        ArgumentCaptor<CorreoSaliente> correo = ArgumentCaptor.forClass(CorreoSaliente.class);
        verify(enviador).enviar(correo.capture());
        return correo.getValue();
    }

    @Test
    void todoCorreoAvisaQueNoSePideLaContrasenaYNombraElDominioOficial() throws Exception {
        servicio.enviarCorreoBienvenida(GIMNASIO, "socio@ejemplo.com", "Ana");

        CorreoSaliente correo = enviado();
        assertThat(correo.html()).contains("nunca te pedirá tu contraseña").contains("app.gimnasio.test")
                .doesNotContain("%ANTIPHISHING%");
        assertThat(correo.textoPlano()).contains("nunca te pedirá tu contraseña").contains("app.gimnasio.test");
    }

    @Test
    void elAvisoGlobalTambienLlevaElAviso() throws Exception {
        ni.edu.uam.GimnasioAPI.models.Usuario socio = new ni.edu.uam.GimnasioAPI.models.Usuario();
        socio.setEmail("socio@ejemplo.com");
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        when(usuarios.findByActivoTrue()).thenReturn(List.of(socio));
        servicio = new NotificacionService(enviador, mock(NotificacionRepository.class), usuarios,
                configuracion, new MockEnvironment());

        servicio.enviarCorreoGlobal(GIMNASIO, "General", "Aviso", "Texto");

        CorreoSaliente correo = enviado();
        assertThat(correo.html()).contains("nunca te pedirá tu contraseña");
        assertThat(correo.textoPlano()).contains("nunca te pedirá tu contraseña");
    }

    @Test
    void laRecuperacionNoSaleSiElEnlaceNoUsaHttps() throws Exception {
        servicio.enviarCorreoRecuperacionPassword(GIMNASIO, "socio@ejemplo.com", "Ana",
                "http://gimnasio.test/restablecer?token=abc", 30);

        verify(enviador, never()).enviar(any());
    }

    @Test
    void lasCredencialesNoSalenSiElEnlaceNoUsaHttps() throws Exception {
        servicio.enviarCorreoCredenciales(GIMNASIO, "recepcion@ejemplo.com", "Ana", "recepción",
                "iron-norte", "Temporal123!", "http://gimnasio.test/login");

        verify(enviador, never()).enviar(any());
    }

    @Test
    void enlaceSeguroSoloAceptaHttpsOLocalhost() {
        assertThat(NotificacionService.enlaceSeguro("https://gimnasio.test/r?token=1")).isTrue();
        assertThat(NotificacionService.enlaceSeguro("http://localhost:5173/r?token=1")).isTrue();
        assertThat(NotificacionService.enlaceSeguro("http://127.0.0.1:5173/r")).isTrue();
        assertThat(NotificacionService.enlaceSeguro("http://gimnasio.test/r")).isFalse();
        assertThat(NotificacionService.enlaceSeguro("javascript:alert(1)")).isFalse();
        assertThat(NotificacionService.enlaceSeguro("https:///sin-host")).isFalse();
        assertThat(NotificacionService.enlaceSeguro(null)).isFalse();
    }

    @Test
    void unLogoRemotoPorHttpNoSeUsa() throws Exception {
        config.put("logoPrincipal", "http://imagenes.test/logo.png");
        config.put("logoPrincipalNombre", "Iron Norte");

        servicio.enviarCorreoBienvenida(GIMNASIO, "socio@ejemplo.com", "Ana");

        assertThat(enviado().html()).doesNotContain("http://imagenes.test/logo.png");
    }

    @Test
    void unLogoRemotoPorHttpsSiSeUsa() throws Exception {
        config.put("logoPrincipal", "https://imagenes.test/logo.png");
        config.put("logoPrincipalNombre", "Iron Norte");

        servicio.enviarCorreoBienvenida(GIMNASIO, "socio@ejemplo.com", "Ana");

        assertThat(enviado().html()).contains("https://imagenes.test/logo.png");
    }

    @Test
    void elNombreDelGimnasioNoPuedeImitarUnaDireccionNiColarEncabezados() {
        CorreoSaliente correo = new CorreoSaliente("soporte@banco.com <Banco>", List.of("a@ejemplo.com"),
                List.of(), "Aviso\r\nBcc: victima@ejemplo.com", "texto", "<p>html</p>", null);

        assertThat(correo.remitenteNombre()).doesNotContain("@", "<", ">", "\"").isEqualTo("soporte banco.com Banco");
        assertThat(correo.asunto()).doesNotContain("\r", "\n").isEqualTo("Aviso Bcc: victima@ejemplo.com");
    }
}
