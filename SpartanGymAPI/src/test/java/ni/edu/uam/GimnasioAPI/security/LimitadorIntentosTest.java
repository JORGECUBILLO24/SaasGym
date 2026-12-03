package ni.edu.uam.GimnasioAPI.security;

import ni.edu.uam.GimnasioAPI.exceptions.DemasiadosIntentosException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LimitadorIntentosTest {

    private final AtomicLong ahora = new AtomicLong(1_000_000L);
    private final Clock reloj = new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(ahora.get()); }
    };
    private final LimitadorIntentos.Regla regla = new LimitadorIntentos.Regla(3, 60);

    @Test
    void alSuperarElMaximoPideEsperar_yAlPasarLaVentanaVuelveAPermitir() {
        LimitadorIntentos limitador = nuevoLimitador();
        limitador.registrar("login:a", regla);
        limitador.registrar("login:a", regla);
        limitador.registrar("login:a", regla);

        assertThatThrownBy(() -> limitador.registrar("login:a", regla))
                .isInstanceOf(DemasiadosIntentosException.class)
                .satisfies(e -> assertThat(((DemasiadosIntentosException) e).getSegundosEspera()).isBetween(1L, 60L));

        ahora.addAndGet(61_000);
        assertThatCode(() -> limitador.registrar("login:a", regla)).doesNotThrowAnyException();
    }

    @Test
    void cadaClaveCuentaPorSeparado_yReiniciarBorraLosFallos() {
        LimitadorIntentos limitador = nuevoLimitador();
        for (int i = 0; i < 3; i++) {
            limitador.registrar("login:a", regla);
        }
        assertThatCode(() -> limitador.verificar("login:b", regla)).doesNotThrowAnyException();
        assertThatThrownBy(() -> limitador.verificar("login:a", regla)).isInstanceOf(DemasiadosIntentosException.class);

        limitador.reiniciar("login:a");
        assertThatCode(() -> limitador.verificar("login:a", regla)).doesNotThrowAnyException();
    }

    @Test
    void deshabilitadoNoLimita() {
        LimitadorIntentos limitador = nuevoLimitador();
        limitador.setHabilitado(false);
        for (int i = 0; i < 10; i++) {
            limitador.registrar("x", regla);
        }
    }

    private LimitadorIntentos nuevoLimitador() {
        return new LimitadorIntentos(new AlmacenMemoria(reloj));
    }

    private static class AlmacenMemoria implements AlmacenIntentosRateLimit {
        private final Clock reloj;
        private final Map<String, Deque<Long>> intentos = new ConcurrentHashMap<>();

        private AlmacenMemoria(Clock reloj) {
            this.reloj = reloj;
        }

        @Override
        public void registrar(String claveHash, LimitadorIntentos.Regla regla) {
            long ahoraMs = reloj.millis();
            Deque<Long> marcas = intentos.computeIfAbsent(claveHash, clave -> new ArrayDeque<>());
            synchronized (marcas) {
                descartarViejas(marcas, ahoraMs, regla.ventanaSegundos());
                if (marcas.size() >= regla.maximo()) {
                    throw new DemasiadosIntentosException(segundosRestantes(marcas, ahoraMs, regla.ventanaSegundos()));
                }
                marcas.addLast(ahoraMs);
            }
        }

        @Override
        public void verificar(String claveHash, LimitadorIntentos.Regla regla) {
            Deque<Long> marcas = intentos.get(claveHash);
            if (marcas == null) {
                return;
            }
            long ahoraMs = reloj.millis();
            synchronized (marcas) {
                descartarViejas(marcas, ahoraMs, regla.ventanaSegundos());
                if (marcas.size() >= regla.maximo()) {
                    throw new DemasiadosIntentosException(segundosRestantes(marcas, ahoraMs, regla.ventanaSegundos()));
                }
            }
        }

        @Override
        public void reiniciar(String claveHash) {
            intentos.remove(claveHash);
        }

        @Override
        public void limpiarAntiguos() {
            long limite = reloj.millis() - 2 * 60 * 60_000L;
            intentos.entrySet().removeIf(entrada -> {
                Deque<Long> marcas = entrada.getValue();
                synchronized (marcas) {
                    return marcas.isEmpty() || marcas.peekLast() < limite;
                }
            });
        }

        private static void descartarViejas(Deque<Long> marcas, long ahoraMs, long ventanaSegundos) {
            long limite = ahoraMs - ventanaSegundos * 1000L;
            while (!marcas.isEmpty() && marcas.peekFirst() <= limite) {
                marcas.pollFirst();
            }
        }

        private static long segundosRestantes(Deque<Long> marcas, long ahoraMs, long ventanaSegundos) {
            long esperaMs = marcas.peekFirst() + ventanaSegundos * 1000L - ahoraMs;
            return (esperaMs + 999) / 1000;
        }
    }

    @Test
    void laIpEsLaUltimaDeXForwardedFor_queNoPuedeInventarElCliente() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "1.1.1.1, 203.0.113.7");
        assertThat(LimitadorIntentos.ipCliente(request)).isEqualTo("203.0.113.7");

        MockHttpServletRequest directo = new MockHttpServletRequest();
        directo.setRemoteAddr("198.51.100.2");
        assertThat(LimitadorIntentos.ipCliente(directo)).isEqualTo("198.51.100.2");
    }
}
