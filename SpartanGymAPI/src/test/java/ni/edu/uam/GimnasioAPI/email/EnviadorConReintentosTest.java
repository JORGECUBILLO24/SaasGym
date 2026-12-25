package ni.edu.uam.GimnasioAPI.email;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class EnviadorConReintentosTest {

    private static final CorreoSaliente CORREO = new CorreoSaliente("Gym", List.of("a@ejemplo.test"), List.of(), "Hola", "hola", "<p>hola</p>", null);

    private final AtomicInteger intentos = new AtomicInteger();

    @Test
    void unFalloPasajeroSeReintentaHastaQueSale() throws Exception {
        enviador(2, new IllegalStateException("sin red")).enviar(CORREO);
        assertThat(intentos).hasValue(3);
    }

    @Test
    void siNoSaleTresVecesLoDice() {
        assertThatThrownBy(() -> enviador(9, new IllegalStateException("sin red")).enviar(CORREO)).hasMessage("sin red");
        assertThat(intentos).hasValue(3);
    }

    @Test
    void unRechazoDelProveedorNoSeRepite() {
        var rechazo = new IllegalStateException("clave inválida", HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "", null, null, null));
        assertThatThrownBy(() -> enviador(9, rechazo).enviar(CORREO)).isSameAs(rechazo);
        assertThat(intentos).hasValue(1);
    }

    private EnviadorConReintentos enviador(int fallos, RuntimeException fallo) {
        return new EnviadorConReintentos(new EnviadorCorreo() {
            @Override public String nombre() { return "prueba"; }
            @Override public boolean estaConfigurado() { return true; }
            @Override public String remitente() { return "r@ejemplo.test"; }
            @Override public boolean soportaLogoInline() { return false; }
            @Override public void enviar(CorreoSaliente correo) {
                if (intentos.incrementAndGet() <= fallos) throw fallo;
            }
        }, null, null, 0);
    }
}
