package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.EnlaceAcceso;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.repositories.PlataformaRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.models.PasswordResetToken;
import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.PasswordResetTokenRepository;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Cada paso del flujo deja una línea en el log (solicitud, enlace emitido, contraseña cambiada)
 * para poder rastrear en Render un "no me llegó el correo" de punta a punta. Ninguna línea
 * lleva el token: ver NotificacionService.registrarEnlaceSoloEnLocal.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PasswordResetService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String ENLACE_NO_VALIDO =
            "El enlace de restablecimiento no es válido o ya fue usado. Solicita uno nuevo.";

    private final UsuarioRepository usuarioRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final SocioRepository socioRepository;
    private final PersonalRepository personalRepository;
    private final PasswordEncoder passwordEncoder;
    private final NotificacionService notificacionService;
    private final AlcanceSucursal alcanceSucursal;
    private final ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository gimnasioRepository;

    @Value("${app.web.reset-password-url:http://localhost:5173/restablecer-contrasena}")
    private String resetPasswordUrl;

    @Value("${app.password-reset.expiration-minutes:30}")
    private long expirationMinutes;

    @Value("${app.plataforma.enlace-acceso-horas:24}")
    private long horasEnlaceAcceso;

    private final PlataformaRepository plataformaRepository;
    private final TenantLookupService tenantLookupService;
    private final PuestoService puestoService;
    private final Environment environment;

    @Transactional
    public void solicitarRestablecimiento(String email) {
        String emailNormalizado = normalizarEmail(email);
        if (emailNormalizado.isBlank()) {
            return;
        }

        usuarioRepository.findByEmailIgnoreCase(emailNormalizado)
                .filter(usuario -> Boolean.TRUE.equals(usuario.getActivo()))
                .ifPresentOrElse(
                        this::crearYEnviarToken,
                        // Solo va al log del servidor: la respuesta al cliente sigue siendo la misma
                        // exista o no el correo. Sin decir cuál: podría ser el de la cuenta de plataforma.
                        () -> log.info("Solicitud de restablecimiento para un correo no registrado o inactivo")
                );
    }

    @Transactional
    public void restablecerPassword(String tokenPlano, String nuevaPassword) {
        validarPassword(nuevaPassword);
        PasswordResetToken token = tokenRepository.findByTokenHashForUpdate(hashToken(tokenPlano))
                .filter(encontrado -> !Boolean.TRUE.equals(encontrado.getUsado()))
                .orElseThrow(() -> new ReglaNegocioException(ENLACE_NO_VALIDO));

        if (token.getFechaExpiracion().isBefore(LocalDateTime.now())) {
            token.setUsado(true);
            tokenRepository.save(token);
            throw new ReglaNegocioException("El enlace de restablecimiento expiró. Solicita uno nuevo.");
        }

        Usuario usuario = token.getUsuario();
        // La cuenta cambió de contraseña o de correo después de emitir el enlace (esos cambios
        // suben auth_version), o fue desactivada: el enlace ya no sirve. Sin esto, quien tuviera
        // el buzón anterior podía quedarse con la cuenta después de un cambio de correo.
        boolean cuentaCambio = token.getAuthVersion() != null
                && !java.util.Objects.equals(token.getAuthVersion(), usuario.getAuthVersion());
        if (cuentaCambio || !Boolean.TRUE.equals(usuario.getActivo())) {
            token.setUsado(true);
            tokenRepository.save(token);
            log.info("Enlace de restablecimiento rechazado para {}: la cuenta cambió o está inactiva", usuario.getEmail());
            throw new ReglaNegocioException(ENLACE_NO_VALIDO);
        }
        usuario.setPasswordHash(passwordEncoder.encode(nuevaPassword));
        // La eligió el propio usuario con el enlace de su correo: ya no es temporal.
        usuario.setDebeCambiarPassword(false);
        usuario.cerrarSesionesAbiertas();
        usuarioRepository.save(usuario);
        token.setUsado(true);
        tokenRepository.save(token);
        invalidarTokensActivos(usuario.getId(), true);
        log.info("Contraseña restablecida por enlace para {}", usuario.getEmail());
    }

    /**
     * Enlace para que un administrador del gimnasio activo entre por primera vez o recupere su
     * acceso. No sale ningún correo: lo entrega quien lo pide, por fuera.
     *
     * <p>Sus sesiones abiertas dejan de servir desde ahora; la contraseña anterior, cuando lo use.
     *
     * @param autor la cuenta de plataforma que lo genera; queda registrada, el enlace no
     */
    @Transactional
    public EnlaceAcceso emitirEnlaceAcceso(UUID usuarioId, Usuario autor) {
        // Con la fila del gimnasio bloqueada: dos enlaces pedidos a la vez no quedan ambos vigentes,
        // y una suspensión simultánea va entera antes o entera después.
        Gimnasio gimnasio = gimnasioRepository.bloquearPorId(TenantContext.requireTenantId())
                .filter(encontrado -> !Boolean.TRUE.equals(encontrado.getEsPlataforma()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Gimnasio no encontrado"));
        Usuario administrador = usuarioRepository.findById(usuarioId)
                .filter(usuario -> Boolean.TRUE.equals(usuario.getActivo())
                        && "ROLE_ADMIN".equals(usuario.getRol().getNombre()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Administrador no encontrado"));
        if (!Boolean.TRUE.equals(gimnasio.getActivo())) {
            throw new ConflictoException("Reactiva el gimnasio antes de generar el enlace.");
        }
        if (tenantLookupService.suspendidoPorPago(gimnasio.getId())) {
            throw new ConflictoException("El gimnasio está suspendido por falta de pago: registra el pago o dale días antes de generar el enlace.");
        }
        exigirDireccionPublica();

        invalidarTokensActivos(administrador.getId(), true);
        // Antes de crear el token, que copia esta versión: al revés nacería anulado.
        administrador.cerrarSesionesAbiertas();
        usuarioRepository.saveAndFlush(administrador);

        LocalDateTime ahora = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS);
        LocalDateTime expira = ahora.plusHours(horasEnlaceAcceso);
        String tokenPlano = crearToken(administrador, expira, true);
        Instant vence = expira.atZone(ZoneId.systemDefault()).toInstant();
        plataformaRepository.registrarEnlace(gimnasio.getId(), administrador, autor, vence);
        log.info("Enlace de acceso para la cuenta {} de {} generado por la cuenta de plataforma {} (vence en {} h)",
                administrador.getId(), gimnasio.getSlug(), autor.getId(), horasEnlaceAcceso);
        return new EnlaceAcceso(construirEnlace(tokenPlano, gimnasio.getSlug()), vence);
    }

    /** Si falta la variable, el valor por defecto es localhost: ese enlace no le serviría a nadie. */
    private void exigirDireccionPublica() {
        boolean enLocal = environment.acceptsProfiles(Profiles.of("local"));
        String direccion = resetPasswordUrl == null ? "" : resetPasswordUrl.trim().toLowerCase(java.util.Locale.ROOT);
        if (enLocal ? !NotificacionService.enlaceSeguro(direccion) : !direccion.startsWith("https://")) {
            throw new ConflictoException("No se puede generar el enlace: configura APP_WEB_RESET_PASSWORD_URL "
                    + "con la dirección https de la web.");
        }
    }

    @Transactional
    public void enviarRestablecimientoGestionado(UUID usuarioId, Authentication auth) {
        Usuario actor = usuarioAutenticado(auth);
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
        validarPermisoGestion(actor, usuario);
        log.info("{} solicitó un enlace de restablecimiento para {}", actor.getEmail(), usuario.getEmail());
        crearYEnviarToken(usuario);
    }

    @Transactional
    public void cambiarPasswordGestionado(UUID usuarioId, String nuevaPassword, Authentication auth) {
        validarPassword(nuevaPassword);
        Usuario actor = usuarioAutenticado(auth);
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
        validarPermisoGestion(actor, usuario);
        String rolObjetivo = usuario.getRol().getNombre();
        // Entre administradores cada uno cambia la suya; si la olvidó, la plataforma restaura el acceso.
        if ("ROLE_ADMIN".equals(rolObjetivo) && !actor.getId().equals(usuario.getId())) {
            throw new AccesoDenegadoException("Cada administrador cambia su propia contraseña.");
        }

        usuario.setPasswordHash(passwordEncoder.encode(nuevaPassword));
        // La conoce quien la puso: el usuario debe cambiarla al entrar.
        usuario.setDebeCambiarPassword(true);
        usuario.cerrarSesionesAbiertas();
        usuarioRepository.save(usuario);
        invalidarTokensActivos(usuario.getId(), true);
        if ("ROLE_SOCIO".equals(rolObjetivo)) {
            notificacionService.registrarNotificacion(usuario, "SEGURIDAD", "Cambiaron tu contraseña",
                    "El personal del gimnasio te puso una contraseña nueva. Si no lo pediste, avisa en recepción.");
        }
        log.info("{} cambió directamente la contraseña de {}", actor.getEmail(), usuario.getEmail());
    }

    private void crearYEnviarToken(Usuario usuario) {
        // Los que entregó la plataforma siguen valiendo: esto lo puede pedir cualquiera que sepa el
        // correo, y sin correo en producción el dueño se quedaría sin ninguno.
        invalidarTokensActivos(usuario.getId(), false);

        String tokenPlano = crearToken(usuario, LocalDateTime.now().plusMinutes(expirationMinutes), false);
        log.info("Enlace de restablecimiento emitido para {} (vence en {} min)", usuario.getEmail(), expirationMinutes);

        String enlace = construirEnlace(tokenPlano, slugDelGimnasio(usuario));
        notificacionService.enviarCorreoRecuperacionPassword(
                usuario.getGimnasioId(),
                usuario.getEmail(),
                obtenerNombreUsuario(usuario),
                enlace,
                expirationMinutes
        );
    }

    private String crearToken(Usuario usuario, LocalDateTime expira, boolean deAcceso) {
        String tokenPlano = generarTokenSeguro();
        PasswordResetToken token = new PasswordResetToken();
        token.setUsuario(usuario);
        token.setTokenHash(hashToken(tokenPlano));
        token.setAuthVersion(usuario.getAuthVersion());
        token.setFechaExpiracion(expira);
        token.setDeAcceso(deAcceso);
        tokenRepository.save(token);
        return tokenPlano;
    }

    private void invalidarTokensActivos(UUID usuarioId, boolean tambienLosDeAcceso) {
        tokenRepository.findByUsuarioIdAndUsadoFalse(usuarioId).stream()
                .filter(token -> tambienLosDeAcceso || !Boolean.TRUE.equals(token.getDeAcceso()))
                .forEach(token -> {
                    token.setUsado(true);
                    tokenRepository.save(token);
                });
    }

    private String generarTokenSeguro() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String tokenPlano) {
        if (tokenPlano == null || tokenPlano.isBlank()) {
            throw new ReglaNegocioException("Token requerido");
        }

        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(tokenPlano.trim().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("No se pudo validar el token de restablecimiento", e);
        }
    }

    /**
     * El enlace lleva el gimnasio: el token se busca dentro de su gimnasio y la web, abierta desde
     * el correo en otro navegador, no sabe cuál es. Sin esto un socio de cualquier gimnasio que no
     * fuera el predeterminado recibía "enlace no válido".
     */
    String construirEnlace(String tokenPlano, String slugGimnasio) {
        String separador = resetPasswordUrl.contains("?") ? "&" : "?";
        String enlace = resetPasswordUrl + separador + "token=" + URLEncoder.encode(tokenPlano, StandardCharsets.UTF_8);
        if (slugGimnasio != null && !slugGimnasio.isBlank()) {
            enlace += "&gimnasio=" + URLEncoder.encode(slugGimnasio.trim(), StandardCharsets.UTF_8);
        }
        return enlace;
    }

    private String slugDelGimnasio(Usuario usuario) {
        if (usuario.getGimnasioId() == null) {
            return null;
        }
        return gimnasioRepository.findById(usuario.getGimnasioId())
                .map(ni.edu.uam.GimnasioAPI.models.Gimnasio::getSlug)
                .orElse(null);
    }

    private Usuario usuarioAutenticado(Authentication auth) {
        if (auth == null || auth.getName() == null) {
            throw new NoAutenticadoException("Usuario no autenticado");
        }
        return usuarioRepository.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new NoAutenticadoException("Usuario autenticado no encontrado"));
    }

    private void validarPermisoGestion(Usuario actor, Usuario objetivo) {
        String rolActor = actor.nombreRol();
        // El rol real: a un superadmin no le cambia la contraseña ningún administrador de su gimnasio.
        String rolObjetivo = objetivo.getRol().getNombre();

        // Con un puesto solo se atiende a socios: ponerle la contraseña a otro del personal sería usar su puesto.
        if ("ROLE_ADMIN".equals(rolActor) && !"ROLE_SUPERADMIN".equals(rolObjetivo)
                && ("ROLE_SOCIO".equals(rolObjetivo) || actor.getId().equals(objetivo.getId())
                || puestoService.permisosDe(actor.getId()).isEmpty())) {
            return;
        }
        if ("ROLE_RECEPCIONISTA".equals(rolActor) && "ROLE_SOCIO".equals(rolObjetivo)) {
            // Recepción solo cambia contraseñas de socios de SU sucursal: cambiar la de otro
            // gimnasio equivale a quedarse con esa cuenta.
            Socio socio = socioRepository.findById(objetivo.getId()).orElse(null);
            if (alcanceSucursal.alcanzaSocio(actor, socio)) {
                return;
            }
            throw new AccesoDenegadoException("Ese socio pertenece a otra sucursal");
        }

        throw new AccesoDenegadoException("No tienes permisos para gestionar la contraseña de este usuario");
    }

    private void validarPassword(String password) {
        ValidacionCuenta.password(password);
    }

    private String normalizarEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(java.util.Locale.ROOT);
    }

    private String obtenerNombreUsuario(Usuario usuario) {
        return socioRepository.findById(usuario.getId())
                .map(Socio::getNombres)
                .or(() -> personalRepository.findById(usuario.getId()).map(Personal::getNombres))
                .orElse("Socio");
    }
}
