package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.CuentaBancariaRequest;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.repositories.CuentaBancariaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** El socio va a tocar ese enlace para pagar: solo https y nada raro dentro. */
class CuentaBancariaEnlaceTest {

    private final CuentaBancariaRepository repositorio = mock(CuentaBancariaRepository.class);
    private final CuentaBancariaService servicio = new CuentaBancariaService(repositorio);

    @Test
    void guardaElEnlaceDeCobroYVacioEsNinguno() {
        when(repositorio.save(any())).thenAnswer(llamada -> llamada.getArgument(0));
        assertThat(servicio.crear(con(" https://pagos.ejemplo.test/gimnasio?id=1 ")).getEnlacePago()).isEqualTo("https://pagos.ejemplo.test/gimnasio?id=1");
        assertThat(servicio.crear(con("  ")).getEnlacePago()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://pagos.ejemplo.test", "javascript:alert(1)", "https://", "pagos.ejemplo.test", "https://a.test/\"onclick"})
    void rechazaLoQueNoEsUnEnlaceSeguro(String enlace) {
        assertThatThrownBy(() -> servicio.crear(con(enlace))).isInstanceOf(ReglaNegocioException.class);
    }

    private static CuentaBancariaRequest con(String enlace) {
        CuentaBancariaRequest pedido = new CuentaBancariaRequest();
        pedido.setBanco("Banco de ejemplo");
        pedido.setTitular("Gimnasio de ejemplo");
        pedido.setTipoCuenta("Ahorro");
        pedido.setMoneda("NIO");
        pedido.setNumeroCuenta("000-111-222");
        pedido.setEnlacePago(enlace);
        return pedido;
    }
}
