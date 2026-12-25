package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.email.CorreoSaliente;
import ni.edu.uam.GimnasioAPI.email.EnviadorCorreo;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Notificacion;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificacionService {

    private static final String LOGO_CID = "gimnasio-logo";
    private static final Pattern MARCADOR_CORREO = Pattern.compile("%(TITULO|LOGO|NOMBRE|INTRO|CONTENIDO|ANTIPHISHING)%");

    /** Avisos globales: cuántas direcciones van en copia oculta por envío (Resend admite hasta 50). */
    static final int DESTINATARIOS_POR_ENVIO = 49;
    private static final Pattern COLOR_HEX = Pattern.compile("^#[0-9a-fA-F]{6}$");
    static final String COLOR_ACENTO_POR_DEFECTO = "#1f5cb8";

    private final EnviadorCorreo enviadorCorreo;
    private final NotificacionRepository notificacionRepository;
    private final UsuarioRepository usuarioRepository;
    private final ConfiguracionAppService configuracionAppService;
    private final Environment environment;

    /** Dirección oficial de la web: es la que se nombra en el aviso antiphishing de cada correo. */
    @Value("${app.web.reset-password-url:}")
    private String urlWeb;

    public Notificacion registrarNotificacion(Usuario usuario, String tipo, String titulo, String mensaje) {
        Notificacion notificacion = new Notificacion();
        notificacion.setUsuario(usuario);
        notificacion.setTipo(tipo);
        notificacion.setTitulo(titulo);
        notificacion.setMensaje(mensaje);
        return notificacionRepository.save(notificacion);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void registrarAvisosPedido(List<Usuario> destinatarios, String titulo, String mensaje) {
        destinatarios.forEach(usuario -> registrarNotificacion(usuario, "PEDIDO", titulo, mensaje));
    }

    @Async
    public void enviarCorreoVencimiento(UUID gimnasioId, String correoDestino, String nombreSocio) {
        if (!correoDisponible(correoDestino)) {
            return;
        }

        try {
            EmailBrand marca = obtenerMarcaCorreo(gimnasioId);
            boolean salio = enviarOGuardar(marca, correoDestino,
                    "Tu membresía en " + marca.nombreGimnasio() + " ha vencido",
                    "Hola " + textoPlano(nombreSocio, "Atleta") + ", tu membresía en " + marca.nombreGimnasio() + " venció. "
                            + "Acércate a recepción para renovar tu plan y continuar entrenando.",
                    construirCorreoVencimientoHtml(nombreSocio, marca));
            if (!salio) return;
            log.info("Correo de vencimiento enviado a: {}", correoDestino);
        } catch (Exception e) {
            log.error("Error al enviar el correo de vencimiento a {}: {}", correoDestino, e.getMessage(), e);
        }
    }

    @Async
    public void enviarCorreoProximoVencimiento(
            UUID gimnasioId, String correoDestino, String nombreSocio, LocalDate fechaVencimiento
    ) {
        if (!correoDisponible(correoDestino)) {
            return;
        }

        try {
            String fecha = fechaVencimiento.format(DateTimeFormatter.ofPattern("dd/MM"));
            EmailBrand marca = obtenerMarcaCorreo(gimnasioId);
            boolean salio = enviarOGuardar(marca, correoDestino,
                    "Tu membresía vence pronto en " + marca.nombreGimnasio(),
                    "Hola " + textoPlano(nombreSocio, "Atleta") + ", tu membresía vence el " + fecha + ". "
                            + "Renuévala en recepción para seguir entrenando sin interrupciones.",
                    construirCorreoProximoVencimientoHtml(nombreSocio, fecha, marca));
            if (!salio) return;
            log.info("Correo de próximo vencimiento enviado a: {}", correoDestino);
        } catch (Exception e) {
            log.error("Error al enviar el correo de próximo vencimiento a {}: {}", correoDestino, e.getMessage(), e);
        }
    }

    /**
     * Código de 6 dígitos para confirmar el correo de una cuenta nueva. Nunca va al log, salvo
     * en el perfil local cuando no hay correo configurado (para poder probar el registro).
     */
    @Async
    public void enviarCodigoVerificacion(UUID gimnasioId, String correoDestino, String nombre, String codigo, int minutosValidez) {
        if (!correoDisponible(correoDestino)) {
            if (environment.acceptsProfiles(Profiles.of("local"))) {
                log.warn("[solo perfil local] Código de verificación para {}: {}", correoDestino, codigo);
            }
            return;
        }
        try {
            EmailBrand marca = obtenerMarcaCorreo(gimnasioId);
            enviar(marca, correoDestino,
                    codigo + " es tu código de " + marca.nombreGimnasio(),
                    "Hola " + textoPlano(nombre, "Atleta") + ", para activar tu cuenta en " + marca.nombreGimnasio()
                            + " escribe este código en la pantalla de registro:\n\n" + codigo + "\n\n"
                            + "Vence en " + minutosValidez + " minutos. Si no creaste una cuenta, ignora este mensaje.",
                    construirCorreoCodigoHtml(nombre, codigo, minutosValidez, marca));
            log.info("Código de verificación enviado a: {}", correoDestino);
        } catch (Exception e) {
            // Sin la traza: la excepción del transporte podría arrastrar el cuerpo con el código.
            log.error("Error al enviar el código de verificación a {}: {}", correoDestino, e.getMessage());
        }
    }

    private String construirCorreoCodigoHtml(String nombre, String codigo, int minutosValidez, EmailBrand marca) {
        String nombreSeguro = escapeHtml(textoPlano(nombre, "Atleta"));
        String intro = "Hola <strong style=\"color:#ffffff;\">" + nombreSeguro + "</strong>, ya casi está lista tu cuenta. Confirma que este correo es tuyo.";
        String contenido = """
                <tr>
                  <td class="email-content-padding" style="padding:26px 30px;">
                    <p style="margin:0 0 14px;color:#c4c4cc;font-size:14px;line-height:1.7;">Escribe este código en la pantalla de registro:</p>
                    <p style="margin:0;padding:16px;background:#09090b;border:1px solid rgba(255,255,255,.12);border-radius:12px;color:#ffffff;font-size:34px;font-weight:900;letter-spacing:10px;text-align:center;">%CODIGO%</p>
                    <p style="margin:18px 0 0;color:#a1a1aa;font-size:12px;line-height:1.6;">Vence en %MINUTOS% minutos. Nadie del gimnasio te pedirá este código. Si no creaste una cuenta, ignora este mensaje.</p>
                  </td>
                </tr>
                """.replace("%CODIGO%", escapeHtml(codigo))
                .replace("%MINUTOS%", String.valueOf(minutosValidez));
        return construirTarjetaCorreoHtml("Confirma tu correo", intro, contenido, marca);
    }

    @Async
    public void enviarCorreoBienvenida(UUID gimnasioId, String correoDestino, String nombreSocio) {
        if (!correoDisponible(correoDestino)) {
            return;
        }

        try {
            EmailBrand marca = obtenerMarcaCorreo(gimnasioId);
            boolean salio = enviarOGuardar(marca, correoDestino,
                    "Bienvenido a " + marca.nombreGimnasio() + " · cuenta creada",
                    "Hola " + textoPlano(nombreSocio, "Atleta") + ", tu cuenta en " + marca.nombreGimnasio() + " está lista.\n\n"
                            + "Pasa por recepción para activar o renovar tu membresía. Al completar el pago, tu acceso quedará habilitado.",
                    construirCorreoBienvenidaHtml(nombreSocio, marca));
            if (!salio) return;
            log.info("Correo de bienvenida enviado a: {}", correoDestino);
        } catch (Exception e) {
            log.error("Error al enviar el correo de bienvenida a {}: {}", correoDestino, e.getMessage(), e);
        }
    }

    /**
     * HU-03: credenciales temporales de una cuenta creada por administración (personal o el
     * administrador de un gimnasio nuevo). La contraseña viaja solo en el cuerpo del correo:
     * nunca se escribe en el log. Al entrar, la API obliga a cambiarla (debeCambiarPassword).
     */
    @Async
    public void enviarCorreoCredenciales(
            UUID gimnasioId, String correoDestino, String nombre, String rolVisible,
            String slugGimnasio, String passwordTemporal, String enlaceLogin
    ) {
        if (!correoDisponible(correoDestino) || !enlaceSeguro(enlaceLogin, "credenciales")) {
            return;
        }

        try {
            EmailBrand marca = obtenerMarcaCorreo(gimnasioId);
            enviar(marca, correoDestino,
                    "Tu acceso a " + marca.nombreGimnasio(),
                    "Hola " + textoPlano(nombre, "equipo") + ", administración creó tu cuenta de "
                            + textoPlano(rolVisible, "personal") + " en " + marca.nombreGimnasio() + ".\n\n"
                            + "Usuario: " + correoDestino + "\n"
                            + "Slug del gimnasio: " + textoPlano(slugGimnasio, "") + "\n"
                            + "Contraseña temporal: " + passwordTemporal + "\n\n"
                            + "Inicia sesión en " + enlaceLogin + ". Al entrar se te pedirá crear tu propia contraseña.",
                    construirCorreoCredencialesHtml(nombre, rolVisible, correoDestino, slugGimnasio, passwordTemporal, enlaceLogin, marca));
            log.info("Correo de credenciales enviado a: {}", correoDestino);
        } catch (Exception e) {
            // Sin la traza completa: el error de envío nunca debe arrastrar el cuerpo con la contraseña.
            log.error("Error al enviar las credenciales a {}: {}", correoDestino, e.getMessage());
        }
    }

    @Async
    public void enviarCorreoRutinaAsignada(
            UUID gimnasioId,
            String correoDestino,
            String nombreSocio,
            String nombreRutina,
            String objetivo,
            String entrenador,
            int totalEjercicios,
            String fechaInicio,
            String fechaFin,
            boolean global
    ) {
        if (!correoDisponible(correoDestino)) {
            return;
        }

        try {
            EmailBrand marca = obtenerMarcaCorreo(gimnasioId);
            boolean salio = enviarOGuardar(marca, correoDestino,
                    "Nueva rutina en " + marca.nombreGimnasio(),
                    "Hola " + textoPlano(nombreSocio, "Atleta") + ", se agregó una rutina para ti en " + marca.nombreGimnasio() + ".\n\n"
                            + "Rutina: " + textoPlano(nombreRutina, "Nueva rutina") + "\n"
                            + "Objetivo: " + textoPlano(objetivo, "Plan de entrenamiento") + "\n"
                            + "Entrenador: " + textoPlano(entrenador, "Equipo " + marca.nombreGimnasio()) + "\n"
                            + "Ejercicios: " + Math.max(totalEjercicios, 0) + "\n"
                            + "Vigencia: " + textoPlano(fechaInicio, "Sin fecha definida") + " – " + textoPlano(fechaFin, "Sin fecha definida") + "\n\n"
                            + "Abre la app para revisar el plan completo.",
                    construirCorreoRutinaAsignadaHtml(
                            nombreSocio, nombreRutina, objetivo, entrenador, totalEjercicios, fechaInicio, fechaFin, global, marca));
            if (!salio) return;
            log.info("Correo de rutina asignada enviado a: {}", correoDestino);
        } catch (Exception e) {
            log.error("Error al enviar correo de rutina asignada a {}: {}", correoDestino, e.getMessage(), e);
        }
    }

    @Async
    public void enviarCorreoRecuperacionPassword(
            UUID gimnasioId, String correoDestino, String nombreUsuario, String enlace, long minutosValidez
    ) {
        if (!correoDisponible(correoDestino)) {
            registrarEnlaceSoloEnLocal(correoDestino, enlace);
            return;
        }
        if (!enlaceSeguro(enlace, "recuperación")) {
            return;
        }

        try {
            EmailBrand marca = obtenerMarcaCorreo(gimnasioId);
            enviar(marca, correoDestino,
                    "Restablece tu contraseña de " + marca.nombreGimnasio(),
                    "Hola " + textoPlano(nombreUsuario, marca.nombreGimnasio()) + ", recibimos una solicitud para cambiar la contraseña.\n\n"
                            + "Usa este enlace para crear una nueva contraseña. Vence en " + minutosValidez + " minutos y solo se puede usar una vez:\n"
                            + enlace + "\n\nSi no solicitaste el cambio, ignora este mensaje.",
                    construirCorreoRecuperacionPasswordHtml(nombreUsuario, enlace, minutosValidez, marca));
            log.info("Correo de recuperacion enviado a: {}", correoDestino);
        } catch (Exception e) {
            // Sin la traza: la excepción del transporte podría arrastrar el cuerpo con el enlace.
            log.error("Error al enviar recuperacion de contraseña a {}: {}", correoDestino, e.getMessage());
            registrarEnlaceSoloEnLocal(correoDestino, enlace);
        }
    }

    /**
     * El enlace lleva el token de restablecimiento en texto plano: quien lo tenga puede cambiar
     * la contraseña de esa cuenta sin conocer la anterior. En la base solo se guarda su hash
     * justamente por eso, así que el log no puede devolverlo en claro.
     *
     * Solo en el perfil "local" se imprime, para poder probar el flujo en la máquina propia
     * sin tener el correo configurado. En cualquier otro entorno (Render) no sale nunca.
     */
    private void registrarEnlaceSoloEnLocal(String correoDestino, String enlace) {
        if (environment.acceptsProfiles(Profiles.of("local"))) {
            log.warn("[solo perfil local] Enlace de recuperacion para {}: {}", correoDestino, enlace);
        }
    }

    @Async
    public void enviarCorreoGlobal(UUID gimnasioId, String tipo, String titulo, String cuerpo) {
        TenantContext.setTenant(gimnasioId);
        try {
            enviarCorreoGlobalDelGimnasio(tipo, titulo, cuerpo);
        } finally {
            TenantContext.clear();
        }
    }

    private void enviarCorreoGlobalDelGimnasio(String tipo, String titulo, String cuerpo) {
        if (!enviadorCorreo.estaConfigurado()) {
            log.warn("Correo no configurado ({}). No se envio el mensaje global por correo.", enviadorCorreo.nombre());
            return;
        }

        List<String> correosDestino = usuarioRepository.findByActivoTrue().stream()
                .map(Usuario::getEmail)
                .filter(email -> email != null && !email.isBlank())
                .map(String::trim)
                .distinct()
                .collect(Collectors.toList());

        if (correosDestino.isEmpty()) {
            log.info("No hay usuarios activos con correo para el mensaje global.");
            return;
        }

        EmailBrand marca = obtenerMarcaCorreo(TenantContext.requireTenantId());
        String asunto = textoPlano(titulo, "Aviso global de " + marca.nombreGimnasio());
        String texto = asunto + " · " + textoPlano(tipo, "General") + "\n\n"
                + textoPlano(cuerpo, "Tienes un nuevo aviso de " + marca.nombreGimnasio() + ".")
                + "\n\nEste aviso también está disponible en tus notificaciones."
                + "\n\n" + avisoAntiphishing(marca.nombreGimnasio());
        String html = construirCorreoGlobalHtml(tipo, asunto, cuerpo, marca);

        int enviados = enviarEnCopiaOculta(marca, correosDestino, asunto, texto, html);
        log.info("Mensaje global enviado por correo a {} de {} usuarios activos.", enviados, correosDestino.size());
    }

    /** A los socios que administración pasó desde un archivo: ya tienen cuenta y les falta su contraseña. */
    @Async
    public void enviarInvitacionSocios(UUID gimnasioId, List<String> correos) {
        if (!enviadorCorreo.estaConfigurado() || correos.isEmpty()) {
            return;
        }
        EmailBrand marca = obtenerMarcaCorreo(gimnasioId);
        String asunto = "Ya tienes cuenta en " + marca.nombreGimnasio();
        String cuerpo = marca.nombreGimnasio() + " ya te registró en su aplicación. Para entrar por primera vez, abre la aplicación, "
                + "toca «¿Olvidaste tu contraseña?», escribe este mismo correo y crea tu contraseña. "
                + "Ahí verás tu membresía, tu código para entrar y tus rutinas.";
        enviarEnCopiaOculta(marca, correos, asunto, cuerpo + "\n\n" + avisoAntiphishing(marca.nombreGimnasio()),
                construirCorreoGlobalHtml("Bienvenida", asunto, cuerpo, marca));
    }

    /**
     * Va al propio remitente con los usuarios en copia oculta (nadie ve los correos de los demás),
     * en tandas: los proveedores limitan cuántas direcciones acepta cada envío.
     */
    private int enviarEnCopiaOculta(EmailBrand marca, List<String> correosDestino, String asunto, String texto, String html) {
        int enviados = 0;
        for (List<String> tanda : enTandas(correosDestino, DESTINATARIOS_POR_ENVIO)) {
            try {
                if (enviadorCorreo.enviarOGuardar(new CorreoSaliente(marca.nombreGimnasio(), List.of(enviadorCorreo.remitente()),
                        tanda, asunto, texto, html, marca.logoInline()))) {
                    enviados += tanda.size();
                }
            } catch (Exception e) {
                log.error("Error al enviar una tanda de un correo para varios ({} destinatarios): {}", tanda.size(), e.getMessage(), e);
            }
        }
        return enviados;
    }

    static <T> List<List<T>> enTandas(List<T> elementos, int tamano) {
        List<List<T>> tandas = new ArrayList<>();
        for (int i = 0; i < elementos.size(); i += tamano) {
            tandas.add(List.copyOf(elementos.subList(i, Math.min(i + tamano, elementos.size()))));
        }
        return tandas;
    }

    /** Para los que llevan un código, un enlace de acceso o una contraseña: si no sale, no se guarda. */
    private void enviar(EmailBrand marca, String destinatario, String asunto, String texto, String html) throws Exception {
        enviadorCorreo.enviar(correo(marca, destinatario, asunto, texto, html));
    }

    /** @return si salió ahora; si no, quedó guardado para reintentarlo */
    private boolean enviarOGuardar(EmailBrand marca, String destinatario, String asunto, String texto, String html) throws Exception {
        return enviadorCorreo.enviarOGuardar(correo(marca, destinatario, asunto, texto, html));
    }

    private CorreoSaliente correo(EmailBrand marca, String destinatario, String asunto, String texto, String html) {
        return new CorreoSaliente(
                marca.nombreGimnasio(), List.of(destinatario), List.of(), asunto,
                texto + "\n\n" + avisoAntiphishing(marca.nombreGimnasio()), html, marca.logoInline());
    }

    public boolean correoConfigurado() {
        return enviadorCorreo.estaConfigurado();
    }

    /** De SaasGym a un dueño o a quien administra la plataforma. */
    @Async
    public void enviarCorreoPlataforma(String correoDestino, String asunto, String titulo, List<String> parrafos) {
        if (!correoDisponible(correoDestino)) {
            return;
        }
        try {
            EmailBrand marca = marcaDeLaPlataforma();
            String contenido = "<tr><td class=\"email-content-padding\" style=\"padding:26px 30px;\">"
                    + parrafos.stream().skip(1).map(parrafo -> "<p style=\"margin:0 0 12px;color:#c4c4cc;font-size:14px;line-height:1.7;\">"
                    + escapeHtml(parrafo) + "</p>").collect(Collectors.joining()) + "</td></tr>";
            enviarOGuardar(marca, correoDestino, asunto, String.join("\n\n", parrafos),
                    construirTarjetaCorreoHtml(escapeHtml(titulo), escapeHtml(parrafos.get(0)), contenido, marca));
        } catch (Exception e) {
            log.error("Error al enviar un correo de la plataforma", e);
        }
    }

    /**
     * Antiphishing: el mismo aviso va al pie de todos los correos, con el dominio oficial, para que
     * el socio reconozca un correo falso aunque copie el logo y los colores del gimnasio.
     */
    String avisoAntiphishing(String nombreGimnasio) {
        String host = hostWeb();
        return nombreGimnasio + " nunca te pedirá tu contraseña, códigos ni pagos por correo. "
                + (host.isEmpty()
                ? "Ante la duda, no abras los enlaces: entra escribiendo tú mismo la dirección del gimnasio."
                : "Los enlaces de este correo solo llevan a " + host + "; ante la duda, escribe esa dirección tú mismo.");
    }

    private String hostWeb() {
        try {
            String host = urlWeb == null || urlWeb.isBlank() ? null : URI.create(urlWeb.trim()).getHost();
            return host == null ? "" : host;
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    /**
     * Un enlace con token o junto a la contraseña temporal solo sale por https: por http viajaría
     * en claro. Se acepta http solo para localhost, para probar en la máquina propia.
     */
    static boolean enlaceSeguro(String enlace) {
        try {
            URI uri = URI.create(enlace == null ? "" : enlace.trim());
            String esquema = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (host.isEmpty()) {
                return false;
            }
            return esquema.equals("https")
                    || (esquema.equals("http") && (host.equals("localhost") || host.equals("127.0.0.1")));
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private boolean enlaceSeguro(String enlace, String tipoCorreo) {
        if (enlaceSeguro(enlace)) {
            return true;
        }
        // Sin el enlace en el log: puede llevar el token.
        log.error("No se envió el correo de {}: el enlace no usa https. Revisa APP_WEB_RESET_PASSWORD_URL.", tipoCorreo);
        return false;
    }

    private boolean correoDisponible(String correoDestino) {
        if (correoDestino == null || correoDestino.isBlank()) {
            log.warn("No se envio correo porque el destinatario esta vacio.");
            return false;
        }
        if (!enviadorCorreo.estaConfigurado()) {
            log.warn("Correo no configurado ({}): falta MAIL_FROM o la clave del proveedor. No se envio correo a {}.",
                    enviadorCorreo.nombre(), correoDestino);
            return false;
        }
        return true;
    }

    private String construirCorreoBienvenidaHtml(String nombreSocio, EmailBrand marca) {
        String nombreSeguro = escapeHtml(textoPlano(nombreSocio, "Atleta"));
        String intro = "Hola <strong style=\"color:#ffffff;\">" + nombreSeguro + "</strong>, tu cuenta fue creada correctamente. Desde hoy formas parte de una comunidad enfocada en disciplina, fuerza y progreso.";
        String contenido = """
                <tr>
                    <td class="email-content-padding" style="padding:26px 30px 8px;">
                    <div style="padding:16px;background:#141416;border:1px solid rgba(255,255,255,.08);border-radius:16px;">
                      <p style="margin:0 0 10px;color:#ffffff;font-size:16px;font-weight:800;">Siguiente paso</p>
                      <p style="margin:0;color:#a1a1aa;font-size:14px;line-height:1.6;">Pasa por recepcion para activar o renovar tu membresia. Al completar el pago, tu acceso quedara habilitado para entrenar.</p>
                    </div>
                  </td>
                </tr>
                <tr>
                    <td class="email-content-padding" style="padding:14px 30px 26px;">
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0">
                      <tr>
                        <td style="padding:14px 0;border-top:1px solid rgba(255,255,255,.08);border-bottom:1px solid rgba(255,255,255,.08);">
                          <table role="presentation" width="100%" cellspacing="0" cellpadding="0">
                            <tr>
                              <td style="width:33%;padding:8px;color:%ACENTO%;font-size:22px;font-weight:900;text-align:center;">Disciplina</td>
                              <td style="width:33%;padding:8px;color:%ACENTO%;font-size:22px;font-weight:900;text-align:center;">Fuerza</td>
                              <td style="width:33%;padding:8px;color:%ACENTO%;font-size:22px;font-weight:900;text-align:center;">Progreso</td>
                            </tr>
                          </table>
                        </td>
                      </tr>
                    </table>
                    <p style="margin:24px 0 0;color:#d4d4d8;font-size:14px;line-height:1.7;">Prepara tus metas. Nosotros nos encargamos de darte el espacio, el control y la motivación para superarlas.</p>
                    <p style="margin:24px 0 0;color:#ffffff;font-size:15px;font-weight:800;">El equipo de %NOMBRE%</p>
                  </td>
                </tr>
                """.replace("%NOMBRE%", escapeHtml(marca.nombreGimnasio()));

        return construirTarjetaCorreoHtml("Bienvenido a la legión", intro, contenido, marca);
    }

    private String construirCorreoCredencialesHtml(
            String nombre, String rolVisible, String correo, String slug, String passwordTemporal,
            String enlaceLogin, EmailBrand marca
    ) {
        String nombreSeguro = escapeHtml(textoPlano(nombre, "equipo"));
        String intro = "Hola <strong style=\"color:#ffffff;\">" + nombreSeguro + "</strong>, administración creó tu cuenta de "
                + escapeHtml(textoPlano(rolVisible, "personal")) + " en " + escapeHtml(marca.nombreGimnasio()) + ".";
        String contenido = """
                <tr>
                  <td class="email-content-padding" style="padding:26px 30px;">
                    <div style="padding:16px;background:#141416;border:1px solid rgba(255,255,255,.08);border-radius:16px;">
                      <p style="margin:0 0 6px;color:#a1a1aa;font-size:12px;">Usuario</p>
                      <p style="margin:0 0 14px;color:#ffffff;font-size:15px;font-weight:800;word-break:break-all;">%CORREO%</p>
                      <p style="margin:0 0 6px;color:#a1a1aa;font-size:12px;">Slug del gimnasio</p>
                      <p style="margin:0 0 14px;color:#ffffff;font-size:15px;font-weight:800;">%SLUG%</p>
                      <p style="margin:0 0 6px;color:#a1a1aa;font-size:12px;">Contraseña temporal</p>
                      <p style="margin:0;color:#ffffff;font-size:15px;font-weight:800;font-family:monospace;word-break:break-all;">%PASSWORD%</p>
                    </div>
                    <a href="%ENLACE%" style="display:inline-block;margin-top:20px;background:%ACENTO%;color:#ffffff;text-decoration:none;font-size:14px;font-weight:800;border-radius:10px;padding:13px 20px;">Iniciar sesión</a>
                    <p style="margin:18px 0 0;color:#c4c4cc;font-size:13px;line-height:1.6;">Al entrar se te pedirá crear tu propia contraseña. No compartas este correo.</p>
                    <p style="margin:24px 0 0;color:#ffffff;font-size:15px;font-weight:800;">El equipo de %NOMBRE%</p>
                  </td>
                </tr>
                """.replace("%CORREO%", escapeHtml(correo))
                .replace("%SLUG%", escapeHtml(textoPlano(slug, "")))
                .replace("%PASSWORD%", escapeHtml(passwordTemporal))
                .replace("%ENLACE%", escapeHtml(enlaceLogin))
                .replace("%NOMBRE%", escapeHtml(marca.nombreGimnasio()));

        return construirTarjetaCorreoHtml("Tu cuenta está lista", intro, contenido, marca);
    }

    private String construirCorreoVencimientoHtml(String nombreSocio, EmailBrand marca) {
        String nombreSeguro = escapeHtml(textoPlano(nombreSocio, "Atleta"));
        String intro = "Hola <strong style=\"color:#ffffff;\">" + nombreSeguro + "</strong>, tu membresía venció y tu acceso está suspendido temporalmente hasta que completes la renovación.";
        String contenido = """
                <tr>
                  <td class="email-content-padding" style="padding:26px 30px;">
                    <div style="padding:16px;background:#141416;border:1px solid rgba(255,255,255,.08);border-radius:16px;">
                      <p style="margin:0 0 10px;color:#fff;font-size:16px;font-weight:800;">Qué hacer ahora</p>
                      <p style="margin:0;color:#a1a1aa;font-size:14px;line-height:1.6;">Acércate a recepción para renovar tu plan y seguir entrenando sin interrupciones.</p>
                    </div>
                    <p style="margin:24px 0 0;color:#fff;font-size:15px;font-weight:800;">El equipo de %NOMBRE%</p>
                  </td>
                </tr>
                """.replace("%NOMBRE%", escapeHtml(marca.nombreGimnasio()));

        return construirTarjetaCorreoHtml("Membresía vencida", intro, contenido, marca);
    }

    private String construirCorreoProximoVencimientoHtml(String nombreSocio, String fecha, EmailBrand marca) {
        String nombreSeguro = escapeHtml(textoPlano(nombreSocio, "Atleta"));
        String intro = "Hola <strong style=\"color:#ffffff;\">" + nombreSeguro
                + "</strong>, tu membresía vence el " + escapeHtml(fecha) + ".";
        String contenido = """
                <tr>
                  <td class="email-content-padding" style="padding:26px 30px;">
                    <div style="padding:16px;background:#141416;border:1px solid rgba(255,255,255,.08);border-radius:16px;">
                      <p style="margin:0 0 10px;color:#fff;font-size:16px;font-weight:800;">Renueva tu membresía</p>
                      <p style="margin:0;color:#a1a1aa;font-size:14px;line-height:1.6;">Acércate a recepción para renovarla y seguir entrenando sin interrupciones.</p>
                    </div>
                    <p style="margin:24px 0 0;color:#fff;font-size:15px;font-weight:800;">El equipo de %NOMBRE%</p>
                  </td>
                </tr>
                """.replace("%NOMBRE%", escapeHtml(marca.nombreGimnasio()));

        return construirTarjetaCorreoHtml("Tu membresía vence pronto", intro, contenido, marca);
    }

    private String construirCorreoRecuperacionPasswordHtml(String nombreUsuario, String enlace, long minutosValidez, EmailBrand marca) {
        String nombreSeguro = escapeHtml(textoPlano(nombreUsuario, marca.nombreGimnasio()));
        String enlaceSeguro = escapeHtml(enlace);
        String intro = "Hola <strong style=\"color:#ffffff;\">" + nombreSeguro + "</strong>, recibimos una solicitud para cambiar la contraseña de tu cuenta.";
        String contenido = """
                <tr>
                  <td class="email-content-padding" style="padding:26px 30px;">
                    <p style="margin:0 0 18px;color:#c4c4cc;font-size:14px;line-height:1.7;">Usa el botón para crear una contraseña nueva. El enlace vence en %MINUTOS% minutos y solo puede utilizarse una vez.</p>
                    <a href="%ENLACE%" style="display:inline-block;background:%ACENTO%;color:#ffffff;text-decoration:none;font-size:14px;font-weight:800;border-radius:10px;padding:13px 20px;">Restablecer contraseña</a>
                    <p style="margin:18px 0 0;color:#c4c4cc;font-size:12px;line-height:1.6;">Si el botón no abre, copia y pega este enlace en tu navegador:</p>
                    <p style="margin:8px 0 0;padding:12px;background:#09090b;border:1px solid rgba(255,255,255,.08);border-radius:10px;color:#e5e7eb;font-size:12px;line-height:1.5;word-break:break-all;">%ENLACE%</p>
                    <p style="margin:22px 0 0;color:#a1a1aa;font-size:12px;line-height:1.6;">Si no solicitaste este cambio, puedes ignorar este mensaje.</p>
                  </td>
                </tr>
                """.replace("%MINUTOS%", String.valueOf(minutosValidez))
                .replace("%ENLACE%", enlaceSeguro);

        return construirTarjetaCorreoHtml("Restablece tu contraseña", intro, contenido, marca);
    }

    private String construirCorreoRutinaAsignadaHtml(
            String nombreSocio,
            String nombreRutina,
            String objetivo,
            String entrenador,
            int totalEjercicios,
            String fechaInicio,
            String fechaFin,
            boolean global,
            EmailBrand marca
    ) {
        String nombreSeguro = escapeHtml(textoPlano(nombreSocio, "Atleta"));
        String rutinaSegura = escapeHtml(textoPlano(nombreRutina, "Nueva rutina"));
        String objetivoSeguro = escapeHtml(textoPlano(objetivo, "Plan de entrenamiento"));
        String entrenadorSeguro = escapeHtml(textoPlano(entrenador, "Equipo " + marca.nombreGimnasio()));
        String inicioSeguro = escapeHtml(textoPlano(fechaInicio, "Sin fecha definida"));
        String finSeguro = escapeHtml(textoPlano(fechaFin, "Sin fecha definida"));
        String alcance = global ? "Rutina global" : "Rutina personal";
        String intro = "Hola <strong style=\"color:#ffffff;\">" + nombreSeguro + "</strong>, tienes una nueva rutina en " + escapeHtml(marca.nombreGimnasio()) + ".";
        String contenido = """
                <tr>
                  <td class="email-content-padding" style="padding:26px 30px 8px;">
                    <div style="padding:18px;background:#141416;border:1px solid rgba(255,255,255,.08);border-radius:16px;">
                      <p style="margin:0 0 8px;color:%ACENTO%;font-size:12px;font-weight:900;letter-spacing:2px;text-transform:uppercase;">%ALCANCE%</p>
                      <p style="margin:0;color:#ffffff;font-size:20px;font-weight:900;line-height:1.25;">%RUTINA%</p>
                      <p style="margin:12px 0 0;color:#a1a1aa;font-size:14px;line-height:1.6;">%OBJETIVO%</p>
                    </div>
                  </td>
                </tr>
                <tr>
                  <td class="email-content-padding" style="padding:14px 30px 26px;">
                    <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="border-collapse:separate;border-spacing:0 10px;">
                      <tr>
                        <td style="padding:14px;background:#0a0a0b;border:1px solid rgba(255,255,255,.08);border-radius:12px;color:#d4d4d8;font-size:14px;">Entrenador</td>
                        <td style="padding:14px;background:#0a0a0b;border:1px solid rgba(255,255,255,.08);border-radius:12px;color:#ffffff;font-size:14px;font-weight:800;text-align:right;">%ENTRENADOR%</td>
                      </tr>
                      <tr>
                        <td style="padding:14px;background:#0a0a0b;border:1px solid rgba(255,255,255,.08);border-radius:12px;color:#d4d4d8;font-size:14px;">Ejercicios</td>
                        <td style="padding:14px;background:#0a0a0b;border:1px solid rgba(255,255,255,.08);border-radius:12px;color:#ffffff;font-size:14px;font-weight:800;text-align:right;">%EJERCICIOS%</td>
                      </tr>
                      <tr>
                        <td style="padding:14px;background:#0a0a0b;border:1px solid rgba(255,255,255,.08);border-radius:12px;color:#d4d4d8;font-size:14px;">Inicio</td>
                        <td style="padding:14px;background:#0a0a0b;border:1px solid rgba(255,255,255,.08);border-radius:12px;color:#ffffff;font-size:14px;font-weight:800;text-align:right;">%INICIO%</td>
                      </tr>
                      <tr>
                        <td style="padding:14px;background:#0a0a0b;border:1px solid rgba(255,255,255,.08);border-radius:12px;color:#d4d4d8;font-size:14px;">Fin</td>
                        <td style="padding:14px;background:#0a0a0b;border:1px solid rgba(255,255,255,.08);border-radius:12px;color:#ffffff;font-size:14px;font-weight:800;text-align:right;">%FIN%</td>
                      </tr>
                    </table>
                    <p style="margin:16px 0 0;color:#d4d4d8;font-size:14px;line-height:1.7;">Abre la app para revisar el plan completo antes de entrenar.</p>
                    <p style="margin:24px 0 0;color:#ffffff;font-size:15px;font-weight:800;">El equipo de %NOMBRE%</p>
                  </td>
                </tr>
                """
                .replace("%ALCANCE%", escapeHtml(alcance))
                .replace("%RUTINA%", rutinaSegura)
                .replace("%OBJETIVO%", objetivoSeguro)
                .replace("%ENTRENADOR%", entrenadorSeguro)
                .replace("%EJERCICIOS%", String.valueOf(Math.max(totalEjercicios, 0)))
                .replace("%INICIO%", inicioSeguro)
                .replace("%FIN%", finSeguro)
                .replace("%NOMBRE%", escapeHtml(marca.nombreGimnasio()));

        return construirTarjetaCorreoHtml("Nueva rutina agregada", intro, contenido, marca);
    }

    private String construirCorreoGlobalHtml(String tipo, String titulo, String cuerpo, EmailBrand marca) {
        String categoria = escapeHtml(textoPlano(tipo, "General"));
        String tituloSeguro = escapeHtml(textoPlano(titulo, "Aviso global"));
        String nombreSeguro = escapeHtml(marca.nombreGimnasio());
        String cuerpoSeguro = escapeHtml(textoPlano(cuerpo, "Tienes un nuevo aviso de " + marca.nombreGimnasio() + "."))
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .replace("\n", "<br/>");
        String intro = "<span style=\"display:inline-block;margin-bottom:10px;color:%ACENTO%;font-size:12px;font-weight:900;letter-spacing:2px;text-transform:uppercase;\">" + categoria + "</span><br/>" + cuerpoSeguro;
        String contenido = """
                <tr>
                  <td class="email-content-padding" style="padding:26px 30px;">
                    <div style="padding:16px;background:#141416;border:1px solid rgba(255,255,255,.08);border-radius:16px;">
                      <p style="margin:0;color:#ffffff;font-size:14px;line-height:1.7;">Este aviso también está disponible en tus notificaciones de %NOMBRE%.</p>
                    </div>
                  </td>
                </tr>
                """.replace("%NOMBRE%", nombreSeguro);

        return construirTarjetaCorreoHtml(tituloSeguro, intro, contenido, marca);
    }

    private String construirTarjetaCorreoHtml(String titulo, String introHtml, String contenidoHtml, EmailBrand marca) {
        String plantilla = """
                <!doctype html>
                <html lang="es">
                <head>
                  <meta charset="UTF-8" />
                  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
                  <title>%TITULO%</title>
                  <style>
                    @media only screen and (max-width: 620px) {
                      .email-outer-padding { padding: 18px 8px !important; }
                      .email-heading { padding: 26px 20px 22px !important; }
                      .email-content-padding { padding-right: 20px !important; padding-left: 20px !important; }
                      .email-footer { padding: 18px 20px 22px !important; }
                    }
                  </style>
                </head>
                <body style="margin:0;padding:0;background:#080809;color:#e7e9ee;font-family:Arial,'Segoe UI',Roboto,Helvetica,sans-serif;-webkit-font-smoothing:antialiased;">
                  <div style="display:none!important;visibility:hidden;opacity:0;color:#080809;height:0;width:0;overflow:hidden;mso-hide:all;">%NOMBRE% · %TITULO%</div>
                  <table role="presentation" class="email-outer-padding" width="100%" cellspacing="0" cellpadding="0" bgcolor="#080809" style="background:#080809;padding:28px 14px;">
                    <tr>
                      <td align="center">
                        <table role="presentation" width="100%" cellspacing="0" cellpadding="0" bgcolor="#111113" style="max-width:600px;background:#111113;border:1px solid #2a2a2e;border-radius:16px;overflow:hidden;">
                          <tr><td height="4" bgcolor="%ACENTO%" style="height:4px;background:%ACENTO%;font-size:0;line-height:0;">&nbsp;</td></tr>
                          <tr>
                            <td class="email-heading" style="padding:30px 36px 26px;text-align:center;border-bottom:1px solid #29292d;">
                              %LOGO%
                              <h1 style="margin:16px 0 0;font-size:23px;line-height:1.3;color:#fafafa;font-weight:750;letter-spacing:-.3px;">%TITULO%</h1>
                              <p style="margin:10px auto 0;max-width:440px;color:#c4c4cc;font-size:14px;line-height:1.65;">%INTRO%</p>
                            </td>
                          </tr>
                          %CONTENIDO%
                          <tr>
                            <td class="email-footer" style="padding:18px 36px 22px;border-top:1px solid #29292d;">
                              <p style="margin:0 0 8px;color:#d4d4d8;font-size:12px;line-height:1.6;text-align:center;">%ANTIPHISHING%</p>
                              <p style="margin:0;color:#a1a1aa;font-size:11px;line-height:1.6;text-align:center;">Mensaje automático de %NOMBRE%. Por favor, no respondas a este correo.</p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """;
        Map<String, String> reemplazos = Map.of(
                "%TITULO%", titulo,
                "%LOGO%", construirLogoHtml(marca),
                "%NOMBRE%", escapeHtml(marca.nombreGimnasio()),
                "%INTRO%", introHtml,
                "%CONTENIDO%", contenidoHtml,
                "%ANTIPHISHING%", escapeHtml(avisoAntiphishing(marca.nombreGimnasio()))
        );
        Matcher matcher = MARCADOR_CORREO.matcher(plantilla);
        StringBuffer html = new StringBuffer();
        while (matcher.find()) {
            matcher.appendReplacement(html, Matcher.quoteReplacement(reemplazos.get(matcher.group())));
        }
        matcher.appendTail(html);
        // El color de acento lo elige cada gimnasio en Configuración (accentColor).
        return html.toString().replace("%ACENTO%", marca.colorAcento());
    }

    private String construirLogoHtml(EmailBrand marca) {
        String nombre = escapeHtml(marca.nombreGimnasio());
        if (marca.logoSrc() != null && !marca.logoSrc().isBlank()) {
            return """
                    <img src="%LOGO%" alt="%NOMBRE%" style="display:block;max-width:190px;max-height:96px;width:auto;height:auto;margin:0 auto 12px;object-fit:contain;" />
                    <div style="font-size:11px;line-height:1;letter-spacing:4px;text-transform:uppercase;color:%ACENTO%;font-weight:800;">%NOMBRE%</div>
                    """
                    .replace("%LOGO%", escapeHtml(marca.logoSrc()))
                    .replace("%NOMBRE%", nombre);
        }

        return """
                <div style="display:inline-block;padding:14px 22px;border:1px solid #33383f;border-radius:14px;background:#20242c;">
                  <div style="font-size:24px;line-height:1;color:#f4f5f7;font-weight:800;letter-spacing:1px;">%NOMBRE%</div>
                </div>
                """.replace("%NOMBRE%", nombre);
    }

    private EmailBrand marcaDelGimnasioActual() {
        Map<String, Object> config = configuracionAppService.obtener();
        String nombreGimnasio = stringConfig(config, "gymName", "Gimnasio");
        String acento = colorAcento(config);
        String logo = logoConfiguradoParaNombre(config, nombreGimnasio, "logoPrincipal", "logoPrincipalNombre");
        if (logo.isEmpty()) {
            logo = logoConfiguradoParaNombre(config, nombreGimnasio, "logoAcceso", "logoAccesoNombre");
        }

        // Un logo subido (data:) solo se puede mostrar incrustado por CID. Si el transporte no lo
        // soporta (Brevo), se usa el encabezado de texto con el nombre del gimnasio.
        if (logo.startsWith("data:image/") && enviadorCorreo.soportaLogoInline()) {
            try {
                int coma = logo.indexOf(',');
                int puntoComa = logo.indexOf(';');
                if (coma > 0 && puntoComa > "data:".length()) {
                    String contentType = logo.substring("data:".length(), puntoComa);
                    byte[] bytes = Base64.getDecoder().decode(logo.substring(coma + 1));
                    return new EmailBrand(nombreGimnasio, "cid:" + LOGO_CID, contentType, bytes, acento);
                }
            } catch (Exception e) {
                log.warn("No se pudo leer el logo configurado para el correo: {}", e.getMessage());
            }
        }

        // Solo https: un logo por http se puede cambiar en el camino por otra imagen.
        if (logo.startsWith("https://")) {
            return new EmailBrand(nombreGimnasio, logo, null, null, acento);
        }

        return new EmailBrand(nombreGimnasio, "", null, null, acento);
    }

    static String colorAcento(Map<String, Object> config) {
        Object valor = config == null ? null : config.get("accentColor");
        String color = valor instanceof String texto ? texto.trim() : "";
        return COLOR_HEX.matcher(color).matches() ? color.toLowerCase(Locale.ROOT) : COLOR_ACENTO_POR_DEFECTO;
    }

    /** Los correos a quienes administran la plataforma son de SaasGym, no de un gimnasio. */
    private EmailBrand marcaDeLaPlataforma() {
        if (enviadorCorreo.soportaLogoInline()) {
            try (InputStream logo = NotificacionService.class.getResourceAsStream("/correo/logo-saasgym.png")) {
                if (logo != null) {
                    return new EmailBrand("SaasGym", "cid:" + LOGO_CID, "image/png", logo.readAllBytes(), COLOR_ACENTO_POR_DEFECTO);
                }
            } catch (IOException e) {
                log.warn("No se pudo leer el logo de SaasGym para el correo: {}", e.getMessage());
            }
        }
        return new EmailBrand("SaasGym", "", null, null, COLOR_ACENTO_POR_DEFECTO);
    }

    private EmailBrand obtenerMarcaCorreo(UUID gimnasioId) {
        if (Gimnasio.PLATAFORMA_ID.equals(gimnasioId)) {
            return marcaDeLaPlataforma();
        }
        TenantContext.setTenant(gimnasioId);
        try {
            return marcaDelGimnasioActual();
        } finally {
            TenantContext.clear();
        }
    }

    private String logoConfiguradoParaNombre(Map<String, Object> config, String nombreActual, String claveLogo, String claveNombre) {
        String logo = stringConfig(config, claveLogo, "");
        String nombreLogo = stringConfig(config, claveNombre, "").trim();
        boolean coincide = nombreLogo.isEmpty()
                ? nombreActual.equalsIgnoreCase("Gimnasio")
                : nombreLogo.equalsIgnoreCase(nombreActual.trim());
        return coincide ? logo : "";
    }

    private String stringConfig(Map<String, Object> config, String clave, String valorDefault) {
        Object valor = config.get(clave);
        if (valor instanceof String texto && !texto.isBlank()) {
            return texto.trim();
        }
        return valorDefault;
    }

    private String escapeHtml(String valor) {
        if (valor == null) {
            return "";
        }
        return valor
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String textoPlano(String valor, String predeterminado) {
        return valor == null || valor.isBlank() ? predeterminado : valor.trim();
    }

    private record EmailBrand(String nombreGimnasio, String logoSrc, String contentType, byte[] logoBytes, String colorAcento) {
        private CorreoSaliente.LogoInline logoInline() {
            boolean hay = logoBytes != null && logoBytes.length > 0 && contentType != null && !contentType.isBlank();
            return hay ? new CorreoSaliente.LogoInline(LOGO_CID, contentType, logoBytes) : null;
        }
    }
}
