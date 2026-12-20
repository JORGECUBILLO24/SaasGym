package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.AuthResponse;
import ni.edu.uam.GimnasioAPI.exceptions.NoAutenticadoException;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.List;

/**
 * Inicio de sesión con la cuenta de Google de la persona (web y app).
 *
 * <p>Regla del gimnasio: entra quien tenga en Google el mismo correo, verificado, que su cuenta
 * del gimnasio (el correo al que le enviamos los avisos). No se crean cuentas desde Google. El
 * gimnasio sale de la cabecera del slug, así que el correo se busca solo dentro de ese gimnasio.
 *
 * <p>GOOGLE_CLIENT_ID admite varios clientes separados por comas (por ejemplo el web y el que usa
 * la app). GOOGLE_ACCOUNT_LINKS («sub=correo,…») sigue sirviendo para vincular a mano una cuenta
 * de Google cuyo correo no coincide.
 */
@Service
public class GoogleLoginService {
    private final UsuarioRepository usuarios;
    private final AuthService authService;
    private final JwtDecoder decoder;
    private final String[] vinculaciones;

    @Autowired
    public GoogleLoginService(
            UsuarioRepository usuarios,
            AuthService authService,
            @Value("${GOOGLE_CLIENT_ID:}") String clientes,
            @Value("${GOOGLE_ACCOUNT_LINKS:}") String cuentas) {
        this(usuarios, authService, decodificadorGoogle(clientes), cuentas);
    }

    GoogleLoginService(UsuarioRepository usuarios, AuthService authService, JwtDecoder decoder, String cuentas) {
        this.usuarios = usuarios;
        this.authService = authService;
        this.decoder = decoder;
        this.vinculaciones = cuentas == null ? new String[0] : cuentas.split(",");
    }

    /** Verifica firma, emisor, audiencia (uno de nuestros clientes) y que Google verificó el correo. */
    static JwtDecoder decodificadorGoogle(String clientes) {
        List<String> permitidos = Arrays.stream(clientes == null ? new String[0] : clientes.split(","))
                .map(String::trim).filter(c -> !c.isBlank()).toList();
        if (permitidos.isEmpty()) return null;
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri("https://www.googleapis.com/oauth2/v3/certs").build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefault(),
                new JwtClaimValidator<String>("iss",
                        issuer -> "https://accounts.google.com".equals(issuer) || "accounts.google.com".equals(issuer)),
                new JwtClaimValidator<List<String>>("aud", aud -> aud != null && aud.stream().anyMatch(permitidos::contains)),
                new JwtClaimValidator<Boolean>("email_verified", Boolean.TRUE::equals)));
        return decoder;
    }

    public AuthResponse login(String credential) {
        if (decoder == null || credential == null || credential.isBlank() || credential.length() > 8192) {
            throw new NoAutenticadoException("El acceso con Google no está disponible.");
        }

        Jwt identidad;
        try {
            identidad = decoder.decode(credential);
        } catch (JwtException ex) {
            throw new NoAutenticadoException("No se pudo verificar la identidad de Google.");
        }

        String sub = identidad.getSubject();
        String correoGoogle = identidad.getClaimAsString("email");
        if (sub == null || sub.isBlank() || correoGoogle == null || correoGoogle.isBlank() || identidad.getExpiresAt() == null) {
            throw new NoAutenticadoException("No se pudo verificar la identidad de Google.");
        }

        // Una vinculación manual manda; si no hay, el correo verificado de Google.
        String correo = Arrays.stream(vinculaciones)
                .map(String::trim)
                .map(vinculacion -> vinculacion.split("=", 2))
                .filter(partes -> partes.length == 2 && sub.equals(partes[0].trim()))
                .map(partes -> partes[1].trim())
                .findFirst()
                .orElse(correoGoogle.trim());

        var usuario = usuarios.findByEmailIgnoreCase(correo)
                .filter(cuenta -> Boolean.TRUE.equals(cuenta.getActivo()))
                .orElseThrow(() -> new NoAutenticadoException(
                        "No hay una cuenta activa en este gimnasio con el correo " + correo
                                + ". Usa la cuenta de Google con el correo que registraste en el gimnasio."));
        // Google ya comprobó que ese correo es de esta persona: cuenta como verificado.
        if (!Boolean.TRUE.equals(usuario.getCorreoVerificado()) && correo.equalsIgnoreCase(correoGoogle.trim())) {
            usuario.setCorreoVerificado(true);
            usuario = usuarios.save(usuario);
        }
        return authService.iniciarSesion(usuario);
    }
}
