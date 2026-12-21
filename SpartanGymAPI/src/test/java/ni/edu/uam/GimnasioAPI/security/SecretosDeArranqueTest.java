package ni.edu.uam.GimnasioAPI.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecretosDeArranqueTest {

    private static final String LARGO_32 = "abcdefghijklmnopqrstuvwxyz012345";
    private static final String LARGO_31 = "abcdefghijklmnopqrstuvwxyz01234";

    private static MockEnvironment entorno(String jwt, String qr, String... perfiles) {
        MockEnvironment entorno = new MockEnvironment();
        entorno.setActiveProfiles(perfiles);
        if (jwt != null) entorno.setProperty("jwt.secret", jwt);
        if (qr != null) entorno.setProperty("app.qr.secret", qr);
        return entorno;
    }

    @Test
    void treintaYDosCaracteresBastan() {
        assertThatCode(() -> SecretosDeArranque.exigir(entorno(LARGO_32, LARGO_32, "default")))
                .doesNotThrowAnyException();
    }

    @Test
    void treintaYUnoNoBastan_yDiceCualEsLaCorta() {
        assertThatThrownBy(() -> SecretosDeArranque.exigir(entorno(LARGO_31, LARGO_32, "default")))
                .isInstanceOf(SecretosInvalidosException.class)
                .hasMessageContaining("JWT_SECRET es demasiado corta")
                .hasMessageNotContaining("ATTENDANCE_QR_SECRET es")
                .hasMessageNotContaining(LARGO_31);
        assertThatThrownBy(() -> SecretosDeArranque.exigir(entorno(LARGO_32, LARGO_31, "default")))
                .hasMessageContaining("ATTENDANCE_QR_SECRET es demasiado corta")
                .hasMessageNotContaining("JWT_SECRET es");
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
