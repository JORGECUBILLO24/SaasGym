package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Estado;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Modalidad;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Movimiento;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Vigencia;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Los bordes de fecha de la suscripción: aquí un día de más o de menos deja a un gimnasio sin servicio. */
class ReglaSuscripcionTest {

    private static final LocalDate VENCE = LocalDate.of(2027, 3, 20);

    @AfterEach
    void restablecer() {
        FechaNegocio.restablecer();
    }

    @ParameterizedTest(name = "a {0} días del vencimiento: {1}")
    @CsvSource({
            "30, AL_DIA", "8, AL_DIA",
            "7, POR_VENCER", "1, POR_VENCER", "0, POR_VENCER",
            "-1, VENCIDO", "-3, VENCIDO",
            "-4, SUSPENDIDO_POR_PAGO", "-400, SUSPENDIDO_POR_PAGO"})
    void elEstadoSaleDeLosDiasQueFaltan(int faltan, Estado esperado) {
        LocalDate hoy = VENCE.minusDays(faltan);

        assertThat(ReglaSuscripcion.estado(Modalidad.COBRO, VENCE, hoy)).isEqualTo(esperado);
        assertThat(ReglaSuscripcion.diasRestantes(VENCE, hoy)).isEqualTo(faltan);
        assertThat(ReglaSuscripcion.suspendido(VENCE, hoy)).isEqualTo(esperado == Estado.SUSPENDIDO_POR_PAGO);
    }

    @ParameterizedTest(name = "prueba, a {0} días de terminar: {1}")
    @CsvSource({"30, PRUEBA", "8, PRUEBA", "7, POR_VENCER", "0, POR_VENCER", "-1, VENCIDO", "-3, VENCIDO", "-4, SUSPENDIDO_POR_PAGO"})
    void laPruebaTerminaConElMismoCalendario(int faltan, Estado esperado) {
        assertThat(ReglaSuscripcion.estado(Modalidad.PRUEBA, VENCE, VENCE.minusDays(faltan))).isEqualTo(esperado);
    }

    @Test
    void sinCobroNuncaSeSuspende() {
        assertThat(ReglaSuscripcion.estado(Modalidad.SIN_COBRO, null, LocalDate.of(2099, 1, 1))).isEqualTo(Estado.SIN_COBRO);
        assertThat(ReglaSuscripcion.suspendido(null, LocalDate.of(2099, 1, 1))).isFalse();
    }

    @Test
    void elCambioDeDiaEsElDelGimnasioYNoElDelServidor() {
        // Último día con servicio: el 23. A las 23:59 de Managua en UTC ya es el 24.
        FechaNegocio.usarReloj(Clock.fixed(Instant.parse("2027-03-24T05:59:59Z"), ZoneId.of("America/Managua")));
        assertThat(ReglaSuscripcion.suspendido(VENCE, FechaNegocio.hoy())).isFalse();

        FechaNegocio.usarReloj(Clock.fixed(Instant.parse("2027-03-24T00:00:00Z"), ZoneId.of("America/Managua")));
        assertThat(ReglaSuscripcion.suspendido(VENCE, FechaNegocio.hoy())).isFalse();

        FechaNegocio.usarReloj(Clock.fixed(Instant.parse("2027-03-24T06:00:00Z"), ZoneId.of("America/Managua")));
        assertThat(ReglaSuscripcion.suspendido(VENCE, FechaNegocio.hoy())).isTrue();
    }

    @Test
    void seMarcaPorDarDeBajaAlCumplirTreintaDiasSuspendido() {
        LocalDate suspendidoDesde = ReglaSuscripcion.primerDiaSuspendido(VENCE);
        assertThat(suspendidoDesde).isEqualTo(LocalDate.of(2027, 3, 24));

        assertThat(ReglaSuscripcion.porDarDeBaja(suspendidoDesde, suspendidoDesde.plusDays(29))).isFalse();
        assertThat(ReglaSuscripcion.porDarDeBaja(suspendidoDesde, suspendidoDesde.plusDays(30))).isTrue();
        assertThat(ReglaSuscripcion.porDarDeBaja(null, LocalDate.of(2099, 1, 1))).isFalse();
    }

    @Test
    void sinMovimientosNoHayCobro() {
        assertThat(ReglaSuscripcion.calcular(List.of())).isEqualTo(new Vigencia(Modalidad.SIN_COBRO, null));
    }

    @ParameterizedTest(name = "{0} + {1} meses = {2}")
    @CsvSource({
            "2027-01-31, 1, 2027-02-28", "2028-01-31, 1, 2028-02-29", "2027-03-31, 1, 2027-04-30",
            "2027-01-31, 2, 2027-03-31", "2027-12-15, 1, 2028-01-15", "2028-02-29, 12, 2029-02-28"})
    void unMesTerminaElMismoDiaOElUltimoSiNoExiste(LocalDate vence, int meses, LocalDate esperado) {
        assertThat(vence(cobro(vence), pago(meses))).isEqualTo(esperado);
    }

    @Test
    void variosPagosSeguidosNoPierdenElDiaDelMes() {
        LocalDate enero = LocalDate.of(2027, 1, 31);

        // Sin recordar el 31, febrero lo dejaría para siempre en 28.
        assertThat(vence(cobro(enero), pago(1), pago(1))).isEqualTo(LocalDate.of(2027, 3, 31));
        assertThat(vence(cobro(enero), pago(1), pago(1), pago(1))).isEqualTo(LocalDate.of(2027, 4, 30));
    }

    @Test
    void elPagoDuranteLaPruebaSeSumaAlFinalYLaVuelveCobro() {
        assertThat(ReglaSuscripcion.calcular(List.of(prueba(VENCE), pago(1))))
                .isEqualTo(new Vigencia(Modalidad.COBRO, LocalDate.of(2027, 4, 20)));
    }

    @Test
    void losDiasDuranteLaPruebaNoLaVuelvenCobro() {
        assertThat(ReglaSuscripcion.calcular(List.of(prueba(VENCE), dias(5))))
                .isEqualTo(new Vigencia(Modalidad.PRUEBA, VENCE.plusDays(5)));
    }

    @Test
    void elPagoDeUnSuspendidoCuentaDesdeElDiaEnQueSeRegistra() {
        LocalDate hoy = LocalDate.of(2027, 5, 10);

        assertThat(vence(cobro(VENCE), pagoDesde(1, hoy))).isEqualTo(LocalDate.of(2027, 6, 10));
        assertThat(vence(cobro(VENCE), diasDesde(5, hoy))).isEqualTo(LocalDate.of(2027, 5, 15));
    }

    @Test
    void anularElUltimoPagoDevuelveLaFechaDeAntes() {
        assertThat(vence(cobro(VENCE), anulado(pago(3)))).isEqualTo(VENCE);
        // También si había reactivado un gimnasio suspendido: vuelve a estarlo.
        assertThat(vence(cobro(VENCE), anulado(pagoDesde(1, LocalDate.of(2027, 5, 10))))).isEqualTo(VENCE);
    }

    @Test
    void anularUnPagoViejoQuitaSoloSusMeses() {
        assertThat(vence(cobro(VENCE), anulado(pago(1)), pago(1), dias(4), pago(2)))
                .isEqualTo(LocalDate.of(2027, 6, 24));
    }

    @Test
    void anularElPagoQueReactivoNoMandaLosPosterioresAlPasado() {
        LocalDate reactivado = LocalDate.of(2027, 5, 10);

        // El gimnasio trabajó desde el 10 de mayo: el pago que sí vale cubre desde ahí.
        assertThat(vence(cobro(VENCE), anulado(pagoDesde(1, reactivado)), pago(1))).isEqualTo(LocalDate.of(2027, 6, 10));
        assertThat(vence(cobro(VENCE), anulado(pagoDesde(1, reactivado)), dias(3))).isEqualTo(LocalDate.of(2027, 5, 13));
    }

    @Test
    void anularElPrimerPagoDeUnoSinCobroLoDevuelveASinCobro() {
        LocalDate hoy = LocalDate.of(2027, 5, 10);
        Vigencia sinCobro = new Vigencia(Modalidad.SIN_COBRO, null);

        assertThat(ReglaSuscripcion.calcular(List.of(anulado(pagoDesde(1, hoy))))).isEqualTo(sinCobro);
        // Los días que se dieron mientras cobraba no bastan para seguir cobrándole.
        assertThat(ReglaSuscripcion.calcular(List.of(anulado(pagoDesde(1, hoy)), dias(5)))).isEqualTo(sinCobro);
        assertThat(ReglaSuscripcion.calcular(List.of(anulado(pagoDesde(1, hoy)), dias(5), pago(1))))
                .isEqualTo(new Vigencia(Modalidad.COBRO, LocalDate.of(2027, 6, 15)));
    }

    @Test
    void laFechaPuestaAManoMandaSobreLoAnterior() {
        LocalDate fija = LocalDate.of(2027, 8, 1);

        assertThat(vence(cobro(VENCE), pago(1), cobro(fija))).isEqualTo(fija);
        assertThat(vence(cobro(VENCE), anulado(pago(1)), cobro(fija))).isEqualTo(fija);
        assertThat(vence(cobro(VENCE), anulado(pagoDesde(1, LocalDate.of(2027, 5, 10))), cobro(fija), pago(1)))
                .isEqualTo(LocalDate.of(2027, 9, 1));
    }

    @Test
    void volverASinCobroBorraLaFecha() {
        assertThat(ReglaSuscripcion.calcular(List.of(cobro(VENCE), pago(1), Movimiento.vigencia(Modalidad.SIN_COBRO, null))))
                .isEqualTo(new Vigencia(Modalidad.SIN_COBRO, null));
    }

    @ParameterizedTest
    @EnumSource(Modalidad.class)
    void soloSinCobroVaSinFecha(Modalidad modalidad) {
        Vigencia vigencia = ReglaSuscripcion.calcular(List.of(
                Movimiento.vigencia(modalidad, modalidad == Modalidad.SIN_COBRO ? null : VENCE)));

        assertThat(vigencia.venceEl() == null).isEqualTo(vigencia.modalidad() == Modalidad.SIN_COBRO);
    }

    private static LocalDate vence(Movimiento... movimientos) {
        return ReglaSuscripcion.calcular(List.of(movimientos)).venceEl();
    }

    private static Movimiento cobro(LocalDate vence) {
        return Movimiento.vigencia(Modalidad.COBRO, vence);
    }

    private static Movimiento prueba(LocalDate vence) {
        return Movimiento.vigencia(Modalidad.PRUEBA, vence);
    }

    private static Movimiento pago(int meses) {
        return Movimiento.pago(meses, null, false);
    }

    private static Movimiento pagoDesde(int meses, LocalDate desde) {
        return Movimiento.pago(meses, desde, false);
    }

    private static Movimiento dias(int dias) {
        return Movimiento.dias(dias, null);
    }

    private static Movimiento diasDesde(int dias, LocalDate desde) {
        return Movimiento.dias(dias, desde);
    }

    private static Movimiento anulado(Movimiento pago) {
        return Movimiento.pago(pago.cantidad(), pago.desde(), true);
    }
}
