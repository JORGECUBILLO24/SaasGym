package ni.edu.uam.GimnasioAPI.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;

@Service
public class JwtService {
    // Solo se usa como respaldo en el perfil "local"; fuera de ese perfil, jwt.secret es obligatorio.
    private static final String DEFAULT_SECRET = "VGhpc0lzQVNlY3JldEtleUZvclNwYXJ0YW5HeW1BUEkyMDI2MTIzNDU2Nzg5";

    @Value("${jwt.secret:}")
    private String secretKey;

    @Value("${jwt.expiration:86400000}")
    private long jwtExpiration;

    private final Environment environment;

    public JwtService(Environment environment) {
        this.environment = environment;
    }

    // Falla el arranque si falta JWT_SECRET fuera del perfil local, en vez de usar el secreto por defecto en silencio.
    @PostConstruct
    void validarSecret() {
        if (secretKey != null && !secretKey.isBlank()) {
            return;
        }
        if (Arrays.asList(environment.getActiveProfiles()).contains("local")) {
            secretKey = DEFAULT_SECRET;
            return;
        }
        throw new IllegalStateException(
                "jwt.secret no esta configurado (variable de entorno JWT_SECRET). "
                        + "Es obligatoria fuera del perfil 'local'.");
    }

    /** Para proteger otras cosas que tampoco pueden leerse desde la base (ver SegundoFactorService). */
    public String secreto() {
        return secretKey;
    }

    /** Claim con la versión de credenciales del usuario (ver Usuario.authVersion). */
    static final String CLAIM_VERSION = "av";
    static final String CLAIM_GYM_ID = "gimnasioId";
    static final String CLAIM_ROL = "rol";
    static final String CLAIM_SUCURSAL = "sucursalId";

    // Genera el token a partir de los datos del usuario
    public String generateToken(UserDetails userDetails) {
        return generateToken(userDetails, null);
    }

    /**
     * El rol y la sucursal viajan en el token para que el cliente los conozca (HU-05), pero la
     * API no autoriza con ellos: en cada petición los vuelve a leer de la base.
     */
    public String generateToken(UserDetails userDetails, UUID sucursalId) {
        Map<String, Object> claims = new HashMap<>();
        if (sucursalId != null) {
            claims.put(CLAIM_SUCURSAL, sucursalId.toString());
        }
        if (userDetails instanceof UserDetailsImpl detalles && detalles.getUsuario() != null) {
            claims.put(CLAIM_VERSION, versionDe(detalles));
            UUID gimnasioId = detalles.getUsuario().getGimnasioId();
            if (gimnasioId == null) {
                throw new IllegalStateException("El usuario no tiene un gimnasio asignado.");
            }
            claims.put(CLAIM_GYM_ID, gimnasioId.toString());
            if (detalles.getUsuario().getRol() != null) {
                claims.put(CLAIM_ROL, detalles.getUsuario().nombreRol());
            }
        }
        return generateToken(claims, userDetails);
    }

    public String generateToken(Map<String, Object> extraClaims, UserDetails userDetails) {
        return Jwts.builder()
                .claims(extraClaims)
                .subject(userDetails.getUsername()) // En nuestro caso, el email
                .issuedAt(new Date(System.currentTimeMillis()))
                .expiration(new Date(System.currentTimeMillis() + jwtExpiration))
                .signWith(getSignInKey(), Jwts.SIG.HS256)
                .compact();
    }

    // Valida si el token le pertenece al usuario y si no ha expirado
    public boolean isTokenValid(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        return (username.equals(userDetails.getUsername())) && !isTokenExpired(token)
                && versionVigente(token, userDetails);
    }

    // Al cambiar o restablecer la contraseña sube la versión del usuario y los tokens emitidos
    // antes dejan de valer: quien robó una sesión la pierde en cuanto el dueño cambia la clave.
    private boolean versionVigente(String token, UserDetails userDetails) {
        if (!(userDetails instanceof UserDetailsImpl detalles) || detalles.getUsuario() == null) {
            return true;
        }
        return extractVersion(token) == versionDe(detalles);
    }

    /** La versión de credenciales con la que se emitió; un token anterior a ese claim vale como 0. */
    public int extractVersion(String token) {
        Number version = extractClaim(token, claims -> claims.get(CLAIM_VERSION, Number.class));
        return version == null ? 0 : version.intValue();
    }

    private static int versionDe(UserDetailsImpl detalles) {
        Integer version = detalles.getUsuario().getAuthVersion();
        return version == null ? 0 : version;
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public UUID extractGimnasioId(String token) {
        String gimnasioId = extractClaim(token, claims -> claims.get(CLAIM_GYM_ID, String.class));
        if (gimnasioId == null) {
            throw new IllegalArgumentException("El token no contiene el gimnasio.");
        }
        return UUID.fromString(gimnasioId);
    }

    private boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    private Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSignInKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    // Traduce el texto del properties a una llave criptográfica real
    private SecretKey getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
