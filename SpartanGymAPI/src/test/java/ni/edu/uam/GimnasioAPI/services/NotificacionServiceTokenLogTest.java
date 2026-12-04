package ni.edu.uam.GimnasioAPI.services;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * El enlace de recuperación lleva el token en texto plano. En la base solo se guarda su hash,
 * así que el log no puede entregarlo en claro: estos tests leen lo que realmente se escribe
 * en el log y verifican que el token no aparezca fuera del perfil "local".
 */
class NotificacionServiceTokenLogTest {

    private static final String TOKEN = "TOKEN-SECRETO-NO-DEBE-SALIR-EN-LOGS";
    private static final String ENLACE =
            "https://gimnasio.example.com/restablecer-contrasena?token=" + TOKEN;
    private static final UUID GIMNASIO_ID = UUID.randomUUID();

    private final Logger logger = (Logger) LoggerFactory.getLogger(NotificacionService.class);
    private final ListAppender<ILoggingEvent> capturados = new ListAppender<>();

    private JavaMailSender mailSender;

    @BeforeEach
    void capturarLog() {
        capturados.start();
        logger.addAppender(capturados);
        mailSender = mock(JavaMailSender.class);
        when(mailSender.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
    }

    @AfterEach
    void soltarLog() {
        logger.detachAppender(capturados);
    }

    private NotificacionService servicio(String remitente, String... perfiles) {
        MockEnvironment entorno = new MockEnvironment();
        entorno.setActiveProfiles(perfiles);
        NotificacionService servicio = new NotificacionService(
                mailSender,
                mock(NotificacionRepository.class),
                mock(UsuarioRepository.class),
                mock(ConfiguracionAppService.class),
                entorno
        );
        ReflectionTestUtils.setField(servicio, "correoEmisor", remitente);
        return servicio;
    }

    private List<String> lineas() {
        return capturados.list.stream().map(ILoggingEvent::getFormattedMessage).toList();
    }

    private boolean algunaLineaContieneElToken() {
        return lineas().stream().anyMatch(linea -> linea.contains(TOKEN));
    }

    @Test
    void envioFallido_enProduccion_registraElErrorPeroNoElToken() {
        doThrow(new MailSendException("puerto SMTP bloqueado")).when(mailSender).send(any(MimeMessage.class));

        servicio("gym@ejemplo.com", "default")
                .enviarCorreoRecuperacionPassword(GIMNASIO_ID, "socio@ejemplo.com", "Ana", ENLACE, 30);

        assertTrue(lineas().stream().anyMatch(l -> l.contains("Error al enviar recuperacion")),
                "el fallo tiene que seguir quedando registrado");
        assertFalse(algunaLineaContieneElToken(), "el token no puede aparecer en el log: " + lineas());
    }

    @Test
    void correoSinConfigurar_enProduccion_noRegistraElToken() {
        servicio("", "default")
                .enviarCorreoRecuperacionPassword(GIMNASIO_ID, "socio@ejemplo.com", "Ana", ENLACE, 30);

        assertTrue(lineas().stream().anyMatch(l -> l.contains("no configurado")),
                "tiene que quedar registrado que el correo no está configurado");
        assertFalse(algunaLineaContieneElToken(), "el token no puede aparecer en el log: " + lineas());
    }

    @Test
    void enPerfilLocal_siRegistraElEnlaceParaPoderProbarSinCorreo() {
        servicio("", "local")
                .enviarCorreoRecuperacionPassword(GIMNASIO_ID, "socio@ejemplo.com", "Ana", ENLACE, 30);

        assertTrue(algunaLineaContieneElToken(), "en local el enlace debe verse para probar el flujo");
    }

    // ---------------- HU-03: credenciales temporales ----------------

    private static final String CLAVE_TEMPORAL = "ClaveTemporalDePrueba123";

    @Test
    void credenciales_llevanUsuarioSlugYClaveEnElCorreo() throws Exception {
        servicio("gym@ejemplo.com", "default").enviarCorreoCredenciales(GIMNASIO_ID, "recepcion@ejemplo.com",
                "Ana", "recepción", "spartan-gym", CLAVE_TEMPORAL, "https://gimnasio.example.com/login");

        org.mockito.ArgumentCaptor<MimeMessage> enviado = org.mockito.ArgumentCaptor.forClass(MimeMessage.class);
        org.mockito.Mockito.verify(mailSender).send(enviado.capture());
        java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
        enviado.getValue().writeTo(bytes);
        String correo = bytes.toString(java.nio.charset.StandardCharsets.UTF_8);
        assertTrue(correo.contains(CLAVE_TEMPORAL), "el correo debe incluir la contraseña temporal");
        assertTrue(correo.contains("spartan-gym"), "el correo debe incluir el slug para iniciar sesión");
        assertTrue(correo.contains("recepcion@ejemplo.com"));
        assertFalse(lineas().stream().anyMatch(l -> l.contains(CLAVE_TEMPORAL)), "la clave no puede ir al log: " + lineas());
    }

    @Test
    void credenciales_siFallaElEnvioNoEscribenLaClaveEnElLog() {
        doThrow(new MailSendException("puerto SMTP bloqueado")).when(mailSender).send(any(MimeMessage.class));

        servicio("gym@ejemplo.com", "default").enviarCorreoCredenciales(GIMNASIO_ID, "recepcion@ejemplo.com",
                "Ana", "recepción", "spartan-gym", CLAVE_TEMPORAL, "https://gimnasio.example.com/login");

        assertTrue(lineas().stream().anyMatch(l -> l.contains("Error al enviar las credenciales")));
        assertFalse(lineas().stream().anyMatch(l -> l.contains(CLAVE_TEMPORAL)), "la clave no puede ir al log: " + lineas());
    }
}
