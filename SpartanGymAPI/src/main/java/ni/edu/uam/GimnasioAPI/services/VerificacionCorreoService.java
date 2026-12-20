package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.CodigoVerificacionCorreo;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.CodigoVerificacionCorreoRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Verificación del correo de una cuenta creada desde la web: le enviamos un código de 6 dígitos
 * y la cuenta no puede entrar hasta escribirlo. Así sabemos que el correo es real y suyo.
 *
 * <ul>
 *   <li>Solo se guarda el hash del código (atado al usuario), nunca el código.</li>
 *   <li>Vence a los {@value #MINUTOS_VIGENCIA} minutos y admite {@value #MAXIMO_INTENTOS} intentos.</li>
 *   <li>Un código nuevo pide esperar {@value #SEGUNDOS_ENTRE_ENVIOS} s desde el anterior.</li>
 *   <li>Los errores no dicen si el correo existe: solo «código incorrecto o vencido».</li>
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class VerificacionCorreoService {

    static final int MINUTOS_VIGENCIA = 15;
    static final int MAXIMO_INTENTOS = 5;
    static final int SEGUNDOS_ENTRE_ENVIOS = 60;
    static final String CODIGO_INVALIDO = "El código no es correcto o ya venció. Revisa el correo o pide uno nuevo.";

    private static final SecureRandom AZAR = new SecureRandom();

    private final CodigoVerificacionCorreoRepository codigos;
    private final UsuarioRepository usuarios;
    private final SocioRepository socios;
    private final NotificacionService notificaciones;
    private Clock reloj = Clock.systemDefaultZone();

    void usarReloj(Clock reloj) {
        this.reloj = reloj;
    }

    /** Genera un código nuevo (reemplaza el anterior) y lo envía al correo de la cuenta. */
    @Transactional
    public void enviarCodigo(Usuario usuario) {
        String codigo = String.format("%06d", AZAR.nextInt(1_000_000));
        LocalDateTime ahora = LocalDateTime.now(reloj);
        CodigoVerificacionCorreo registro = codigos.findById(usuario.getId()).orElseGet(CodigoVerificacionCorreo::new);
        registro.setUsuarioId(usuario.getId());
        registro.setCodigoHash(hash(usuario, codigo));
        registro.setExpiraEn(ahora.plusMinutes(MINUTOS_VIGENCIA));
        registro.setIntentos(0);
        registro.setEnviadoEn(ahora);
        codigos.save(registro);
        notificaciones.enviarCodigoVerificacion(usuario.getGimnasioId(), usuario.getEmail(), nombreDe(usuario), codigo, MINUTOS_VIGENCIA);
    }

    /**
     * Comprueba el código. Si es correcto, la cuenta queda verificada y se envía la bienvenida;
     * devuelve el usuario para abrirle la sesión.
     */
    @Transactional(noRollbackFor = ReglaNegocioException.class)
    public Usuario verificar(String email, String codigo) {
        String limpio = codigo == null ? "" : codigo.replaceAll("\\s", "");
        if (!limpio.matches("\\d{6}")) throw new ReglaNegocioException("Escribe los 6 dígitos del código.");
        Usuario usuario = pendiente(email).orElseThrow(() -> new ReglaNegocioException(CODIGO_INVALIDO));
        CodigoVerificacionCorreo registro = codigos.findById(usuario.getId())
                .orElseThrow(() -> new ReglaNegocioException(CODIGO_INVALIDO));

        if (LocalDateTime.now(reloj).isAfter(registro.getExpiraEn())) {
            throw new ReglaNegocioException("El código venció. Pide uno nuevo.");
        }
        if (registro.getIntentos() >= MAXIMO_INTENTOS) {
            throw new ReglaNegocioException("Hiciste demasiados intentos. Pide un código nuevo.");
        }
        boolean coincide = MessageDigest.isEqual(
                registro.getCodigoHash().getBytes(StandardCharsets.US_ASCII),
                hash(usuario, limpio).getBytes(StandardCharsets.US_ASCII));
        if (!coincide) {
            registro.setIntentos(registro.getIntentos() + 1);
            codigos.save(registro);
            int quedan = MAXIMO_INTENTOS - registro.getIntentos();
            throw new ReglaNegocioException(quedan > 0
                    ? "El código no es correcto. Te " + (quedan == 1 ? "queda 1 intento." : "quedan " + quedan + " intentos.")
                    : "Hiciste demasiados intentos. Pide un código nuevo.");
        }

        usuario.setCorreoVerificado(true);
        usuarios.save(usuario);
        codigos.delete(registro);
        notificaciones.enviarCorreoBienvenida(usuario.getGimnasioId(), usuario.getEmail(), nombreDe(usuario));
        return usuario;
    }

    /**
     * Envía un código nuevo si la cuenta está pendiente y ya pasó la espera. No dice si el correo
     * existe: la respuesta al cliente es siempre la misma.
     */
    @Transactional
    public void reenviar(String email) {
        pendiente(email).ifPresent(usuario -> {
            boolean puede = codigos.findById(usuario.getId())
                    .map(r -> !LocalDateTime.now(reloj).isBefore(r.getEnviadoEn().plusSeconds(SEGUNDOS_ENTRE_ENVIOS)))
                    .orElse(true);
            if (puede) enviarCodigo(usuario);
        });
    }

    private Optional<Usuario> pendiente(String email) {
        String correo;
        try {
            correo = ValidacionCuenta.email(email);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
        return usuarios.findByEmailIgnoreCase(correo)
                .filter(u -> Boolean.TRUE.equals(u.getActivo()) && !Boolean.TRUE.equals(u.getCorreoVerificado()));
    }

    private String nombreDe(Usuario usuario) {
        return socios.findById(usuario.getId()).map(Socio::getNombres).orElse("");
    }

    /** SHA-256 del usuario y el código: el mismo código no sirve para otra cuenta. */
    static String hash(Usuario usuario, String codigo) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((usuario.getId() + ":" + codigo).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
