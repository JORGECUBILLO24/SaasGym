package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.junit.jupiter.api.Assertions.*;

class ValidacionPasswordTest {

    @Test
    void aceptaUnaContrasenaRazonable() {
        assertEquals("Gimnasio-2026!", ValidacionCuenta.password("Gimnasio-2026!"));
    }

    @Test
    void rechazaLasMuyComunesSinImportarMayusculas() {
        for (String comun : new String[]{"12345678", "Password123", "QWERTY123", "contraseña"}) {
            assertThrows(ReglaNegocioException.class, () -> ValidacionCuenta.password(comun), comun);
        }
    }

    @Test
    void rechazaUnMismoCaracterRepetido() {
        assertThrows(ReglaNegocioException.class, () -> ValidacionCuenta.password("aaaaaaaaaa"));
        assertThrows(ReglaNegocioException.class, () -> ValidacionCuenta.password("          "));
    }

    @Test
    void elLimiteEsEnBytesComoBCrypt() {
        String justa = "ab".repeat(36); // 72 bytes exactos
        assertEquals(justa, ValidacionCuenta.password(justa));
        assertThrows(ReglaNegocioException.class, () -> ValidacionCuenta.password(justa + "c"));
        // Lo que pasa la validación, BCrypt lo puede procesar.
        assertDoesNotThrow(() -> new BCryptPasswordEncoder().encode("b" + "a".repeat(71)));
        // 37 letras con tilde son 74 bytes: no pasa, en vez de reventar en BCrypt con un 500.
        assertThrows(ReglaNegocioException.class, () -> ValidacionCuenta.password("á".repeat(37)));
        assertFalse(ValidacionCuenta.passwordProcesable("á".repeat(37)));
        assertTrue(ValidacionCuenta.passwordProcesable("corta"));
        assertFalse(ValidacionCuenta.passwordProcesable(null));
    }
}
