package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.email.CorreoSaliente;
import ni.edu.uam.GimnasioAPI.email.EnviadorCorreo;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.env.MockEnvironment;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/**
 * Los correos salen con la marca de cada gimnasio (nombre, color de acento y logo), no con el
 * rojo y el lema fijos de la plantilla original, y por el transporte que esté configurado.
 */
class NotificacionServiceMarcaCorreoTest {

    private static final UUID GIMNASIO = UUID.randomUUID();
    private static final String REMITENTE = "avisos@gimnasio.test";
    private static final String LOGO_PNG = "data:image/png;base64,AQIDBA==";

    private final EnviadorCorreo enviador = mock(EnviadorCorreo.class);
    private final ConfiguracionAppService configuracion = mock(ConfiguracionAppService.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final Map<String, Object> config = new HashMap<>();
    private NotificacionService servicio;

    @BeforeEach
    void preparar() throws Exception {
        when(enviador.estaConfigurado()).thenReturn(true);
        when(enviador.enviarOGuardar(any())).thenCallRealMethod();
        when(enviador.remitente()).thenReturn(REMITENTE);
        when(enviador.nombre()).thenReturn("Prueba");
        when(enviador.soportaLogoInline()).thenReturn(true);
        config.put("gymName", "Iron Norte");
        config.put("accentColor", "#1E90FF");
        when(configuracion.obtener()).thenReturn(config);
        servicio = new NotificacionService(enviador, mock(NotificacionRepository.class), usuarios,
                configuracion, new MockEnvironment());
    }

    private CorreoSaliente enviado() throws Exception {
        ArgumentCaptor<CorreoSaliente> correo = ArgumentCaptor.forClass(CorreoSaliente.class);
        verify(enviador).enviar(correo.capture());
        return correo.getValue();
    }

    @Test
    void laBienvenidaUsaNombreYColorDelGimnasioSinElLemaEspartano() throws Exception {
        servicio.enviarCorreoBienvenida(GIMNASIO, "socio@ejemplo.com", "Ana");

        CorreoSaliente correo = enviado();
        assertThat(correo.remitenteNombre()).isEqualTo("Iron Norte");
        assertThat(correo.destinatarios()).containsExactly("socio@ejemplo.com");
        assertThat(correo.asunto()).contains("Iron Norte");
        assertThat(correo.html()).contains("#1e90ff").doesNotContain("%ACENTO%")
                .doesNotContainIgnoringCase("#e50914").doesNotContainIgnoringCase("#ef4444").doesNotContainIgnoringCase("#f87171");
        assertThat(correo.html()).contains(">Disciplina<", ">Fuerza<", ">Progreso<").doesNotContain(">Honor<");
    }

    @Test
    void unColorInvalidoVuelveAlAcentoPorDefecto() throws Exception {
        config.put("accentColor", "red;background:url(x)");

        servicio.enviarCorreoRecuperacionPassword(GIMNASIO, "socio@ejemplo.com", "Ana", "https://gimnasio.test/r?t=1", 30);

        assertThat(enviado().html()).contains(NotificacionService.COLOR_ACENTO_POR_DEFECTO).doesNotContain("url(x)");
    }

    @Test
    void losCorreosDeLaPlataformaLlevanElLogoYElColorDeSaasGym() throws Exception {
        servicio.enviarCorreoRecuperacionPassword(ni.edu.uam.GimnasioAPI.models.Gimnasio.PLATAFORMA_ID, "admin@ejemplo.com", "Ana",
                "https://gimnasio.test/r?t=1", 30);

        CorreoSaliente correo = enviado();
        assertThat(correo.remitenteNombre()).isEqualTo("SaasGym");
        assertThat(correo.logo().contentType()).isEqualTo("image/png");
        assertThat(correo.logo().contenido()).startsWith(0x89, 'P', 'N', 'G');
        assertThat(correo.html()).contains("cid:" + correo.logo().cid(), "#1f5cb8").doesNotContain("Iron Norte", "#1e90ff");
    }

    @Test
    void elLogoSubidoViajaIncrustadoSiElTransporteLoSoporta() throws Exception {
        config.put("logoPrincipal", LOGO_PNG);
        config.put("logoPrincipalNombre", "Iron Norte");

        servicio.enviarCorreoVencimiento(GIMNASIO, "socio@ejemplo.com", "Ana");

        CorreoSaliente correo = enviado();
        assertThat(correo.logo()).isNotNull();
        assertThat(correo.logo().contenido()).containsExactly(1, 2, 3, 4);
        assertThat(correo.html()).contains("cid:" + correo.logo().cid());
    }

    @Test
    void sinSoporteDeLogoIncrustado_usaElEncabezadoDeTextoYNoUnaImagenRota() throws Exception {
        when(enviador.soportaLogoInline()).thenReturn(false);
        config.put("logoPrincipal", LOGO_PNG);
        config.put("logoPrincipalNombre", "Iron Norte");

        servicio.enviarCorreoVencimiento(GIMNASIO, "socio@ejemplo.com", "Ana");

        CorreoSaliente correo = enviado();
        assertThat(correo.logo()).isNull();
        assertThat(correo.html()).doesNotContain("cid:").contains("Iron Norte");
    }

    @Test
    void elAvisoGlobalVaEnCopiaOcultaPorTandasQueAceptaElProveedor() throws Exception {
        List<Usuario> activos = IntStream.range(0, 120).mapToObj(i -> {
            Usuario usuario = new Usuario();
            usuario.setEmail("socio" + i + "@ejemplo.com");
            return usuario;
        }).toList();
        when(usuarios.findByActivoTrue()).thenReturn(activos);

        servicio.enviarCorreoGlobal(GIMNASIO, "General", "Cierre por feriado", "El lunes no abrimos.");

        ArgumentCaptor<CorreoSaliente> correos = ArgumentCaptor.forClass(CorreoSaliente.class);
        verify(enviador, times(3)).enviar(correos.capture());
        assertThat(correos.getAllValues()).allSatisfy(correo -> {
            assertThat(correo.destinatarios()).containsExactly(REMITENTE);
            assertThat(correo.copiaOculta()).hasSizeLessThanOrEqualTo(NotificacionService.DESTINATARIOS_POR_ENVIO);
        });
        assertThat(correos.getAllValues().stream().flatMap(c -> c.copiaOculta().stream()).distinct().count()).isEqualTo(120);
    }

    @Test
    void siUnaTandaFalla_lasDemasSeEnvianIgual() throws Exception {
        List<Usuario> activos = IntStream.range(0, 60).mapToObj(i -> {
            Usuario usuario = new Usuario();
            usuario.setEmail("socio" + i + "@ejemplo.com");
            return usuario;
        }).toList();
        when(usuarios.findByActivoTrue()).thenReturn(activos);
        doThrow(new IllegalStateException("límite del proveedor")).doNothing().when(enviador).enviar(any());

        servicio.enviarCorreoGlobal(GIMNASIO, "General", "Aviso", "Texto");

        verify(enviador, times(2)).enviar(any());
    }

    @Test
    void sinTransporteConfigurado_noIntentaEnviar() throws Exception {
        when(enviador.estaConfigurado()).thenReturn(false);

        servicio.enviarCorreoBienvenida(GIMNASIO, "socio@ejemplo.com", "Ana");

        verify(enviador, never()).enviar(any());
        verify(enviador, never()).enviarOGuardar(any());
    }
}
