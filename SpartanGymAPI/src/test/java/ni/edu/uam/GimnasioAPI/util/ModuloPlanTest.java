package ni.edu.uam.GimnasioAPI.util;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class ModuloPlanTest {

    @ParameterizedTest
    @CsvSource({
            "POST, /api/inventario, TIENDA",
            "PUT, /api/inventario/1, TIENDA",
            "POST, /api/ventas/productos/pedido, TIENDA",
            "POST, /api/ventas/productos/pedido/ABC/cancelar,",
            "GET, /api/inventario,",
            "POST, /api/finanzas, FINANZAS",
            "POST, /api/reportes/generar, REPORTES",
            "GET, /api/reportes/resumen,",
            "POST, /api/rutinas/global, RUTINAS",
            "POST, /api/rutinas/1/ejercicios/2/completar,",
            "PUT, /api/pagina-gimnasio, PAGINA",
            "POST, /api/comidas/analizar, COMIDAS_IA",
            "POST, /api/comidas,",
            "POST, /api/asistencias/check-in,",
            "POST, /api/pagos/renovar,",
            "POST, /api/finanzasotra,",
    })
    void soloLosCambiosDependenDeUnModulo(String metodo, String ruta, ModuloPlan esperado) {
        assertThat(ModuloPlan.delCambio(metodo, ruta)).isEqualTo(esperado);
    }
}
