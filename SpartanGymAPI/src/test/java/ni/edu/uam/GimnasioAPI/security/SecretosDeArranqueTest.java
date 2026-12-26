package ni.edu.uam.GimnasioAPI.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Arrays;
import java.util.Base64;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class SecretosDeArranqueTest {

    private static final String JWT_VALIDO = base64(32);
    private static final String LARGO_32 = "abcdefghijklmnopqrstuvwxyz012345";
    private static final String LARGO_31 = "abcdefghijklmnopqrstuvwxyz01234";

    private static MockEnvironment entorno(String jwt, String qr, String... perfiles) {
        MockEnvironment entorno = new MockEnvironment();
        entorno.setActiveProfiles(perfiles);
        if (jwt != null) entorno.setProperty("jwt.secret", jwt);
        if (qr != null) entorno.setProperty("app.qr.secret", qr);
        return entorno;
    }

    /** Una clave de mentira de ese tamaño. Con 0xFB el texto lleva + y /, como casi todas las de verdad. */
    private static String base64(int bytes) {
        byte[] clave = new byte[bytes];
        Arrays.fill(clave, (byte) 0xFB);
        return Base64.getEncoder().encodeToString(clave);
    }

    @Test
    void alQrLeBastanTreintaYDosCaracteres() {
        assertThatCode(() -> SecretosDeArranque.exigir(entorno(JWT_VALIDO, LARGO_32, "default")))
                .doesNotThrowAnyException();
    }

    @Test
    void treintaYUnoNoBastan_yDiceCualEsLaCorta() {
        assertThatThrownBy(() -> SecretosDeArranque.exigir(entorno(LARGO_31, LARGO_32, "default")))
                .isInstanceOf(SecretosInvalidosException.class)
                .hasMessageContaining("JWT_SECRET es demasiado corta")
                .hasMessageNotContaining("ATTENDANCE_QR_SECRET es")
                .hasMessageNotContaining(LARGO_31);
        assertThatThrownBy(() -> SecretosDeArranque.exigir(entorno(JWT_VALIDO, LARGO_31, "default")))
                .hasMessageContaining("ATTENDANCE_QR_SECRET es demasiado corta")
                .hasMessageNotContaining("JWT_SECRET es");
    }

    /** 32 caracteres en Base64 son 24 bytes: la API arrancaba y después fallaban todos los inicios de sesión. */
    @Test
    void jwtDe32CaracteresPero24Bytes_esCorta() {
        String jwt = base64(24);
        assertThat(jwt).hasSize(32);
        assertThatThrownBy(() -> SecretosDeArranque.exigir(entorno(jwt, LARGO_32, "default")))
                .isInstanceOf(SecretosInvalidosException.class)
                .hasMessageContaining("JWT_SECRET es demasiado corta")
                .hasMessageContaining("debe tener al menos 32 bytes")
                .hasMessageNotContaining("ATTENDANCE_QR_SECRET es")
                .hasMessageNotContaining(jwt);
    }

    /** El error de JJWT trae el carácter que no pudo leer, aquí un #; el de Spring, si hay un ${...}, todo el valor. */
    @ParameterizedTest
    @ValueSource(strings = {"una#frase#larga#que#no#es#base64#de#verdad", "una#clave#con#simbolos#${algo}#entre#medio"})
    void jwtQueNoEsBase64_loDiceSinEscribirNadaDelValor(String jwt) {
        assertThatThrownBy(() -> SecretosDeArranque.exigir(entorno(jwt, LARGO_32, "default")))
                .isInstanceOf(SecretosInvalidosException.class)
                .hasMessageContaining("JWT_SECRET no es Base64")
                .hasMessageNotContaining("ATTENDANCE_QR_SECRET es")
                .hasMessageNotContaining("#")
                .hasNoCause();
    }

    /**
     * Quien usa JWT_SECRET es JwtService. Si el arranque es más estricto, tumba un servidor que hoy funciona;
     * si es menos, arranca uno donde nadie puede entrar.
     */
    @ParameterizedTest(name = "{0}: {2}")
    @MethodSource("secretosJwt")
    void elArranqueAceptaLosMismosJwtConLosQueSePuedeEntrar(String caso, String jwt, boolean sirve) {
        assertThat(sePuedeEntrar(jwt)).as("JwtService firma y lee").isEqualTo(sirve);
        assertThat(arranca(jwt)).as("el arranque lo acepta").isEqualTo(sirve);
    }

    static Stream<Arguments> secretosJwt() {
        return Stream.of(
                arguments("24 bytes", base64(24), false),
                arguments("31 bytes", base64(31), false),
                arguments("32 bytes", base64(32), true),
                arguments("48 bytes", base64(48), true),
                arguments("sin el relleno del final", base64(32).replace("=", ""), true),
                arguments("con un salto de línea al final", base64(48) + "\n", true),
                arguments("entre comillas", '"' + base64(48) + '"', true),
                arguments("en dos líneas", base64(48) + "\n" + base64(16), false),
                arguments("una frase con guiones", "una-frase-larga-con-guiones-que-no-es-base64", false));
    }

    private static boolean arranca(String jwt) {
        try {
            SecretosDeArranque.exigir(entorno(jwt, LARGO_32, "default"));
            return true;
        } catch (SecretosInvalidosException e) {
            return false;
        }
    }

    private static boolean sePuedeEntrar(String jwt) {
        JwtService servicio = new JwtService(new MockEnvironment());
        ReflectionTestUtils.setField(servicio, "secretKey", jwt);
        ReflectionTestUtils.setField(servicio, "jwtExpiration", 60_000L);
        UserDetails socio = User.withUsername("socio@ejemplo.com").password("x").roles("SOCIO").build();
        try {
            return servicio.isTokenValid(servicio.generateToken(socio), socio);
        } catch (JwtException e) {
            return false;
        }
    }

    @Test
    void ausentesOEnBlanco_fallanConCualquierPerfilQueNoSeaLocal() {
        assertThatThrownBy(() -> SecretosDeArranque.exigir(entorno(null, "   ", "prod")))
                .hasMessageContaining("Falta la variable JWT_SECRET")
                .hasMessageContaining("Falta la variable ATTENDANCE_QR_SECRET");
        assertThatThrownBy(() -> SecretosDeArranque.exigir(entorno(null, null)))
                .isInstanceOf(SecretosInvalidosException.class);
    }

    @Test
    void enLocalNoSeExigen() {
        assertThatCode(() -> SecretosDeArranque.exigir(entorno(null, null, "local"))).doesNotThrowAnyException();
        assertThatCode(() -> SecretosDeArranque.exigir(entorno("corto", null, "local", "otro")))
                .doesNotThrowAnyException();
    }
}
