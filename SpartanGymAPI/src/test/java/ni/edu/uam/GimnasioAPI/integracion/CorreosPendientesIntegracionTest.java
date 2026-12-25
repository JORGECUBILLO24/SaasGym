package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.email.CorreoSaliente;
import ni.edu.uam.GimnasioAPI.email.EnviadorConReintentos;
import ni.edu.uam.GimnasioAPI.email.EnviadorCorreo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.client.HttpClientErrorException;
import tools.jackson.databind.ObjectMapper;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Un correo que no sale se guarda y se vuelve a intentar: Render duerme y los proveedores fallan. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class CorreosPendientesIntegracionTest extends IntegracionPostgresBase {

    @Autowired private JdbcTemplate jdbc;
    @Autowired private ObjectMapper json;

    private final List<CorreoSaliente> enviados = new ArrayList<>();
    private RuntimeException fallo;
    private EnviadorConReintentos enviador;

    @BeforeEach
    void preparar() {
        jdbc.update("DELETE FROM correos_pendientes");
        enviador = new EnviadorConReintentos(new EnviadorCorreo() {
            @Override public String nombre() { return "prueba"; }
            @Override public boolean estaConfigurado() { return true; }
            @Override public String remitente() { return "r@ejemplo.test"; }
            @Override public boolean soportaLogoInline() { return true; }
            @Override public void enviar(CorreoSaliente correo) {
                if (fallo != null) throw fallo;
                enviados.add(correo);
            }
        }, jdbc, json, 0);
    }

    @Test
    void seGuardaYSaleEnteroAlSiguienteIntento() {
        CorreoSaliente correo = new CorreoSaliente("Gym", List.of("a@ejemplo.test"), List.of("b@ejemplo.test"), "Hola", "hola", "<p>hola</p>",
                new CorreoSaliente.LogoInline("logo", "image/png", new byte[]{1, 2, 3}));
        fallo = new IllegalStateException("sin red");
        assertThat(enviador.enviarOGuardar(correo)).isFalse();

        enviador.reintentar();
        assertThat(enviados).as("todavía no toca").isEmpty();

        fallo = null;
        tocaYa();
        enviador.reintentar();

        assertThat(enviados).singleElement().satisfies(salio -> {
            assertThat(salio.destinatarios()).containsExactly("a@ejemplo.test");
            assertThat(salio.copiaOculta()).containsExactly("b@ejemplo.test");
            assertThat(salio.logo().contenido()).containsExactly(1, 2, 3);
        });
        assertThat(cuantos("Pendiente")).isZero();
        assertThat(cuantos("Fallido")).isZero();
    }

    @Test
    void trasVariosIntentosSeDaPorFallidoYYaNoSeRepite() {
        fallo = new IllegalStateException("sin red");
        enviador.enviarOGuardar(simple());
        for (int i = 0; i < EnviadorConReintentos.ESPERAS_MINUTOS.length; i++) {
            tocaYa();
            enviador.reintentar();
        }
        assertThat(cuantos("Fallido")).isOne();

        fallo = null;
        tocaYa();
        enviador.reintentar();
        assertThat(enviados).isEmpty();
    }

    @Test
    void unCorreoMalEscritoFallaDeUnaVez() {
        fallo = new IllegalStateException("destinatario inválido", HttpClientErrorException.create(HttpStatus.BAD_REQUEST, "", null, null, null));
        enviador.enviarOGuardar(simple());
        assertThat(cuantos("Fallido")).isOne();
    }

    private static CorreoSaliente simple() {
        return new CorreoSaliente("Gym", List.of("a@ejemplo.test"), List.of(), "Hola", "hola", "<p>hola</p>", null);
    }

    private void tocaYa() {
        jdbc.update("UPDATE correos_pendientes SET proximo_intento = now() - interval '1 second'");
    }

    private int cuantos(String estado) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM correos_pendientes WHERE estado = ?", Integer.class, estado);
    }
}
