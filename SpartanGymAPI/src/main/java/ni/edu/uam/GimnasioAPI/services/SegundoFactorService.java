package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.exceptions.SegundoFactorException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.util.Totp;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * El segundo paso para entrar en la plataforma: el código del teléfono, además de la contraseña.
 *
 * <p>Si se pierde el teléfono sirven los códigos de respaldo, que se enseñan una sola vez. El secreto se
 * cifra con una clave que sale de JWT_SECRET: si esa variable cambia, solo entran los de respaldo.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SegundoFactorService {

    public record EstadoResponse(boolean activo, int codigosRestantes) {}

    /** {@code uri} es lo que lleva el QR que lee la aplicación del teléfono. */
    public record InicioResponse(String secreto, String uri) {}

    public record CodigosResponse(List<String> codigos) {}

    private record Guardado(String secreto, boolean activo, long ultimoPaso) {}

    private static final int CODIGOS_DE_RESPALDO = 8;
    private static final String LETRAS = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final int IV = 12;

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final SecureRandom azar = new SecureRandom();

    @Transactional(readOnly = true)
    public EstadoResponse estado(UUID usuarioId) {
        Guardado guardado = leer(usuarioId, false);
        return new EstadoResponse(guardado != null && guardado.activo(), jdbc.queryForObject(
                "SELECT COUNT(*) FROM segundo_factor_respaldos WHERE usuario_id = ?", Integer.class, usuarioId));
    }

    /** Prepara el secreto. No se exige nada todavía: falta demostrar que el teléfono lo tiene. */
    @Transactional
    public InicioResponse iniciar(Usuario usuario, String password) {
        exigirPassword(usuario, password);
        Guardado guardado = leer(usuario.getId(), true);
        if (guardado != null && guardado.activo()) {
            throw new ConflictoException("El código ya está activado. Desactívalo antes de cambiar de teléfono.");
        }
        byte[] secreto = new byte[20];
        azar.nextBytes(secreto);
        jdbc.update("""
                INSERT INTO segundo_factor (usuario_id, secreto) VALUES (?, ?)
                ON CONFLICT (usuario_id) DO UPDATE SET secreto = EXCLUDED.secreto, ultimo_paso = 0
                """, usuario.getId(), cifrar(secreto));
        String texto = Totp.base32(secreto);
        return new InicioResponse(texto, "otpauth://totp/SaasGym:" + URLEncoder.encode(usuario.getEmail(), StandardCharsets.UTF_8)
                + "?secret=" + texto + "&issuer=SaasGym");
    }

    @Transactional
    public CodigosResponse activar(UUID usuarioId, String codigo) {
        Guardado guardado = leer(usuarioId, true);
        if (guardado == null || guardado.activo()) {
            throw new ConflictoException("Empieza de nuevo la activación.");
        }
        if (!gastarCodigo(usuarioId, guardado, limpio(codigo))) {
            throw SegundoFactorException.incorrecto();
        }
        jdbc.update("UPDATE segundo_factor SET activado_en = CURRENT_TIMESTAMP WHERE usuario_id = ?", usuarioId);
        List<String> codigos = new ArrayList<>();
        for (int i = 0; i < CODIGOS_DE_RESPALDO; i++) {
            String nuevo = codigoDeRespaldo();
            codigos.add(nuevo);
            jdbc.update("INSERT INTO segundo_factor_respaldos (usuario_id, huella) VALUES (?, ?)", usuarioId, huella(limpio(nuevo)));
        }
        return new CodigosResponse(codigos);
    }

    @Transactional
    public void desactivar(Usuario usuario, String password, String codigo) {
        exigirPassword(usuario, password);
        exigir(usuario.getId(), codigo);
        jdbc.update("DELETE FROM segundo_factor WHERE usuario_id = ?", usuario.getId());
    }

    /** Se llama con la contraseña ya comprobada. Sin segundo paso activado no pide nada. */
    @Transactional
    public void exigir(UUID usuarioId, String codigo) {
        Guardado guardado = leer(usuarioId, true);
        if (guardado == null || !guardado.activo()) {
            return;
        }
        String escrito = limpio(codigo);
        if (escrito.isEmpty()) {
            throw SegundoFactorException.falta();
        }
        if (!gastarCodigo(usuarioId, guardado, escrito) && jdbc.update(
                "DELETE FROM segundo_factor_respaldos WHERE usuario_id = ? AND huella = ?", usuarioId, huella(escrito)) == 0) {
            throw SegundoFactorException.incorrecto();
        }
    }

    // ---------- Utilidades ----------

    /** Con bloqueo, para que dos entradas a la vez no gasten el mismo código. */
    private Guardado leer(UUID usuarioId, boolean bloquear) {
        return jdbc.query("SELECT secreto, activado_en IS NOT NULL AS activo, ultimo_paso FROM segundo_factor WHERE usuario_id = ?"
                        + (bloquear ? " FOR UPDATE" : ""),
                (fila, n) -> new Guardado(fila.getString("secreto"), fila.getBoolean("activo"), fila.getLong("ultimo_paso")), usuarioId)
                .stream().findFirst().orElse(null);
    }

    private boolean gastarCodigo(UUID usuarioId, Guardado guardado, String codigo) {
        byte[] secreto = descifrar(guardado.secreto());
        if (secreto == null) {
            return false;
        }
        long paso = Totp.pasoQueCoincide(secreto, codigo, Totp.paso(Instant.now()), guardado.ultimoPaso());
        if (paso < 0) {
            return false;
        }
        jdbc.update("UPDATE segundo_factor SET ultimo_paso = ? WHERE usuario_id = ?", paso, usuarioId);
        return true;
    }

    private void exigirPassword(Usuario usuario, String password) {
        if (!ValidacionCuenta.passwordProcesable(password) || !passwordEncoder.matches(password, usuario.getPasswordHash())) {
            throw new ReglaNegocioException("La contraseña no es correcta.");
        }
    }

    private String codigoDeRespaldo() {
        StringBuilder codigo = new StringBuilder();
        for (int i = 0; i < 10; i++) {
            codigo.append(i == 5 ? "-" : "").append(LETRAS.charAt(azar.nextInt(LETRAS.length())));
        }
        return codigo.toString();
    }

    private static String limpio(String codigo) {
        return codigo == null ? "" : codigo.replaceAll("[\\s-]", "").toLowerCase(Locale.ROOT);
    }

    private static String huella(String codigo) {
        return HexFormat.of().formatHex(sha256(codigo));
    }

    private static byte[] sha256(String texto) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 no está disponible", e);
        }
    }

    private String cifrar(byte[] secreto) {
        byte[] iv = new byte[IV];
        azar.nextBytes(iv);
        try {
            byte[] cifrado = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(secreto);
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(IV + cifrado.length).put(iv).put(cifrado).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("No se pudo proteger el segundo factor", e);
        }
    }

    /** null si JWT_SECRET cambió desde que se activó. */
    private byte[] descifrar(String guardado) {
        ByteBuffer datos = ByteBuffer.wrap(Base64.getDecoder().decode(guardado));
        byte[] iv = new byte[IV];
        datos.get(iv);
        byte[] cifrado = new byte[datos.remaining()];
        datos.get(cifrado);
        try {
            return cipher(Cipher.DECRYPT_MODE, iv).doFinal(cifrado);
        } catch (GeneralSecurityException e) {
            log.warn("El segundo factor guardado no se puede leer: ¿cambió JWT_SECRET? Solo sirven los códigos de respaldo.");
            return null;
        }
    }

    private Cipher cipher(int modo, byte[] iv) throws GeneralSecurityException {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(modo, new SecretKeySpec(sha256("segundo-factor:" + jwtService.secreto()), "AES"), new GCMParameterSpec(128, iv));
        return cipher;
    }
}
