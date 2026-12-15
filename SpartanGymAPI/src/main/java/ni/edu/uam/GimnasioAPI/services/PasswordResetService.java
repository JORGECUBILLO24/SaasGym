package ni.edu.uam.GimnasioAPI.services;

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
                        // exista o no el correo. Sirve para responder "no me llegó" (correo mal escrito).
                        () -> log.info("Solicitud de restablecimiento para un correo no registrado o inactivo: {}",
                                emailNormalizado)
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
        invalidarTokensActivos(usuario.getId());
        log.info("Contraseña restablecida por enlace para {}", usuario.getEmail());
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

        usuario.setPasswordHash(passwordEncoder.encode(nuevaPassword));
        // La conoce quien la puso: el usuario debe cambiarla al entrar.
        usuario.setDebeCambiarPassword(true);
        usuario.cerrarSesionesAbiertas();
        usuarioRepository.save(usuario);
        invalidarTokensActivos(usuario.getId());
        log.info("{} cambió directamente la contraseña de {}", actor.getEmail(), usuario.getEmail());
    }

    private void crearYEnviarToken(Usuario usuario) {
        invalidarTokensActivos(usuario.getId());

        String tokenPlano = generarTokenSeguro();
        PasswordResetToken token = new PasswordResetToken();
        token.setUsuario(usuario);
        token.setTokenHash(hashToken(tokenPlano));
        token.setAuthVersion(usuario.getAuthVersion());
        token.setFechaExpiracion(LocalDateTime.now().plusMinutes(expirationMinutes));
        tokenRepository.save(token);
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

    private void invalidarTokensActivos(UUID usuarioId) {
        tokenRepository.findByUsuarioIdAndUsadoFalse(usuarioId).forEach(token -> {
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
        String rolActor = actor.getRol().getNombre();
        String rolObjetivo = objetivo.getRol().getNombre();

        if ("ROLE_SUPERADMIN".equals(rolActor)) {
            return;
        }
        if ("ROLE_ADMIN".equals(rolActor) && !"ROLE_SUPERADMIN".equals(rolObjetivo)) {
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
