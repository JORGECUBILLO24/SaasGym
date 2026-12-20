package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.RachaDtos.MiRachaResponse;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RecompensaRequest;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.models.RecompensaRacha;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.AsistenciaRepository;
import ni.edu.uam.GimnasioAPI.repositories.RecompensaRachaRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

/** Racha por asistencia, niveles de la llama y recompensas opcionales del admin. */
class RachaServiceTest {

    private static final UUID SOCIO_ID = UUID.randomUUID();
    private static final LocalDate HOY = LocalDate.of(2026, 12, 19);

    private final RecompensaRachaRepository recompensas = mock(RecompensaRachaRepository.class);
    private final AsistenciaRepository asistencias = mock(AsistenciaRepository.class);
    private final SocioDeSesion socioDeSesion = mock(SocioDeSesion.class);
    private final Authentication auth = new UsernamePasswordAuthenticationToken("socio@ejemplo.com", null, List.of());
    private RachaService servicio;

    @BeforeEach
    void preparar() {
        FechaNegocio.usarReloj(Clock.fixed(HOY.atTime(12, 0).atZone(FechaNegocio.zona()).toInstant(), FechaNegocio.zona()));
        Socio socio = new Socio();
        socio.setUsuarioId(SOCIO_ID);
        when(socioDeSesion.obtener(auth)).thenReturn(socio);
        when(recompensas.save(any())).thenAnswer(i -> i.getArgument(0));
        servicio = new RachaService(recompensas, asistencias, socioDeSesion);
    }

    @AfterEach
    void restablecer() {
        FechaNegocio.restablecer();
    }

    private static Asistencia entrada(LocalDate dia, int hora) {
        Asistencia a = new Asistencia();
        // Se guarda en la hora del servidor, como hace la entidad.
        a.setFechaHora(dia.atTime(hora, 0).atZone(FechaNegocio.zona()).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime());
        return a;
    }

    private static List<Asistencia> diasSeguidos(int cantidad, LocalDate ultimo) {
        List<Asistencia> lista = new ArrayList<>();
        IntStream.range(0, cantidad).forEach(i -> lista.add(entrada(ultimo.minusDays(i), 18)));
        return lista;
    }

    private static RecompensaRacha recompensa(int dias, String titulo, String tipo, Integer pct) {
        RecompensaRacha r = new RecompensaRacha();
        r.setId(UUID.randomUUID());
        r.setDias(dias);
        r.setTitulo(titulo);
        r.setTipo(tipo);
        r.setPorcentaje(pct);
        return r;
    }

    private static Set<LocalDate> diasDe(LocalDate... dias) {
        return new java.util.TreeSet<>(List.of(dias));
    }

    private static Set<LocalDate> rango(LocalDate desde, LocalDate hasta, LocalDate... sinIr) {
        Set<LocalDate> dias = new java.util.TreeSet<>();
        for (LocalDate d = desde; !d.isAfter(hasta); d = d.plusDays(1)) dias.add(d);
        dias.removeAll(List.of(sinIr));
        return dias;
    }

    @Test
    void dosFaltasEnElMesNoCortanLaRacha() {
        // Del 1 al 19 de diciembre, faltó el 5 y el 12: cuenta los 17 días que fue.
        Set<LocalDate> dias = rango(LocalDate.of(2026, 12, 1), HOY, LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 12));
        var estado = RachaService.estado(dias, HOY);
        assertThat(estado.racha()).isEqualTo(17);
        assertThat(estado.faltasMes()).isEqualTo(2);
    }

    @Test
    void conLaTerceraFaltaDelMesSePierdeLaRacha() {
        // Faltó el 5, el 12 y el 15: la racha vuelve a empezar el 16.
        Set<LocalDate> dias = rango(LocalDate.of(2026, 12, 1), HOY,
                LocalDate.of(2026, 12, 5), LocalDate.of(2026, 12, 12), LocalDate.of(2026, 12, 15));
        var estado = RachaService.estado(dias, HOY);
        assertThat(estado.racha()).isEqualTo(4);          // 16, 17, 18 y 19
        assertThat(estado.mejor()).isEqualTo(12);         // del 1 al 14 sin el 5 ni el 12
        assertThat(estado.faltasMes()).isZero();
    }

    @Test
    void tresFaltasSeguidasTambienLaCortan() {
        Set<LocalDate> dias = diasDe(HOY.minusDays(5), HOY.minusDays(4), HOY);
        assertThat(RachaService.racha(dias, HOY)).isEqualTo(1);
    }

    @Test
    void lasFaltasVuelvenACeroAlEmpezarElMes() {
        // Dos faltas a fines de noviembre y dos a inicios de diciembre: nunca son tres en un mes.
        LocalDate hoy = LocalDate.of(2026, 12, 10);
        Set<LocalDate> dias = rango(LocalDate.of(2026, 11, 20), hoy,
                LocalDate.of(2026, 11, 25), LocalDate.of(2026, 11, 28),
                LocalDate.of(2026, 12, 2), LocalDate.of(2026, 12, 6));
        var estado = RachaService.estado(dias, hoy);
        assertThat(estado.racha()).isEqualTo(17);         // 21 días del 20 nov al 10 dic, menos 4 faltas
        assertThat(estado.faltasMes()).isEqualTo(2);
    }

    @Test
    void hoyNoCuentaComoFaltaHastaQueTermina() {
        Set<LocalDate> dias = diasDe(HOY.minusDays(3), HOY.minusDays(1));   // faltó anteayer (1 falta)
        var estado = RachaService.estado(dias, HOY);
        assertThat(estado.racha()).isEqualTo(2);
        assertThat(estado.faltasMes()).isEqualTo(1);
        assertThat(RachaService.estado(Set.of(), HOY).racha()).isZero();
    }

    @Test
    void losDiasAntesDeLaPrimeraEntradaNoSonFaltas() {
        assertThat(RachaService.estado(diasDe(HOY.minusDays(1)), HOY).faltasMes()).isZero();
    }

    @Test
    void dosEntradasElMismoDiaSonUnSoloDia() {
        assertThat(RachaService.diasConAsistencia(List.of(entrada(HOY, 7), entrada(HOY, 19), entrada(HOY.minusDays(1), 8))))
                .containsExactly(HOY.minusDays(1), HOY);
    }

    private static Asistencia entrada(LocalDate dia, int hora, String estado) {
        Asistencia a = entrada(dia, hora);
        a.setEstadoAcceso(estado);
        return a;
    }

    @Test
    void lasEntradasRechazadasNoSumanALaRacha() {
        // Ayer entró sin membresía, anteayer estaba suspendido: solo hoy cuenta.
        assertThat(RachaService.diasConAsistencia(List.of(
                entrada(HOY, 7, "Permitido"),
                entrada(HOY.minusDays(1), 8, "Sin membresia"),
                entrada(HOY.minusDays(2), 8, "Suspendido"),
                entrada(HOY.minusDays(3), 8, "Denegado"))))
                .containsExactly(HOY);
    }

    @Test
    void unRechazoYUnaEntradaPermitidaElMismoDiaCuentanComoUnDia() {
        // Lo rechazan en la mañana, renueva y entra en la tarde: el día cuenta.
        assertThat(RachaService.diasConAsistencia(List.of(
                entrada(HOY, 7, "Sin membresia"),
                entrada(HOY, 17, "Permitido"))))
                .containsExactly(HOY);
    }

    @Test
    void lasEntradasAntiguasSinEstadoSeSiguenContando() {
        // Antes de guardar la decisión no se sabe si fueron permitidas: no se corta la racha.
        assertThat(RachaService.diasConAsistencia(List.of(entrada(HOY, 7), entrada(HOY.minusDays(1), 8, "Permitido"))))
                .containsExactly(HOY.minusDays(1), HOY);
    }

    @Test
    void miRachaNoCuentaLosDiasRechazados() {
        List<Asistencia> lista = new ArrayList<>(diasSeguidos(3, HOY));
        lista.add(entrada(HOY.minusDays(3), 18, "Sin membresia"));
        lista.add(entrada(HOY.minusDays(4), 18, "Permitido"));
        when(asistencias.findBySocioUsuarioIdOrderByFechaHoraDesc(SOCIO_ID)).thenReturn(lista);
        when(recompensas.findByActivaTrueOrderByDiasAsc()).thenReturn(List.of());
        MiRachaResponse r = servicio.miRacha(auth);
        // El día rechazado (16) es una falta, no un día de racha: 15, 17, 18 y 19.
        assertThat(r.racha()).isEqualTo(4);
        assertThat(r.faltasMes()).isEqualTo(1);
        assertThat(r.faltasPermitidasMes()).isEqualTo(3);
    }

    @Test
    void laLlamaSubeDeNivelALos15YA30() {
        assertThat(RachaService.nivel(0)).isEqualTo("APAGADA");
        assertThat(RachaService.nivel(14)).isEqualTo("ENCENDIDA");
        assertThat(RachaService.nivel(15)).isEqualTo("EPICA");
        assertThat(RachaService.nivel(29)).isEqualTo("EPICA");
        assertThat(RachaService.nivel(30)).isEqualTo("LEGENDARIA");
    }

    @Test
    void sinReglasSoloHayLlama() {
        when(asistencias.findBySocioUsuarioIdOrderByFechaHoraDesc(SOCIO_ID)).thenReturn(diasSeguidos(3, HOY));
        when(recompensas.findByActivaTrueOrderByDiasAsc()).thenReturn(List.of());
        MiRachaResponse r = servicio.miRacha(auth);
        assertThat(r.racha()).isEqualTo(3);
        assertThat(r.fueHoy()).isTrue();
        assertThat(r.recompensas()).isEmpty();
        assertThat(r.siguiente()).isNull();
    }

    @Test
    void lasRecompensasDelAdminSeReflejanConLaRacha() {
        when(asistencias.findBySocioUsuarioIdOrderByFechaHoraDesc(SOCIO_ID)).thenReturn(diasSeguidos(16, HOY.minusDays(1)));
        when(recompensas.findByActivaTrueOrderByDiasAsc()).thenReturn(List.of(
                recompensa(7, "Batido gratis", "PREMIO", null),
                recompensa(15, "10 % en tu mensualidad", "DESCUENTO", 10),
                recompensa(30, "Mes gratis", "PREMIO", null)));
        MiRachaResponse r = servicio.miRacha(auth);
        assertThat(r.racha()).isEqualTo(16);
        assertThat(r.fueHoy()).isFalse();
        assertThat(r.nivel()).isEqualTo("EPICA");
        assertThat(r.recompensas()).extracting(x -> x.alcanzada()).containsExactly(true, true, false);
        assertThat(r.siguiente().recompensa().titulo()).isEqualTo("Mes gratis");
        assertThat(r.siguiente().diasFaltantes()).isEqualTo(14);
    }

    @Test
    void recepcionVeLaRachaDeUnSocioConLoQueYaAlcanzo() {
        UUID otro = UUID.randomUUID();
        when(asistencias.findBySocioUsuarioIdOrderByFechaHoraDesc(otro)).thenReturn(diasSeguidos(16, HOY));
        when(recompensas.findByActivaTrueOrderByDiasAsc()).thenReturn(List.of(
                recompensa(7, "Batido gratis", "PREMIO", null),
                recompensa(15, "10 % en tu mensualidad", "DESCUENTO", 10),
                recompensa(30, "Mes gratis", "PREMIO", null)));

        var r = servicio.rachaDeSocio(otro);

        assertThat(r.racha()).isEqualTo(16);
        assertThat(r.fueHoy()).isTrue();
        assertThat(r.nivel()).isEqualTo("EPICA");
        assertThat(r.alcanzadas()).extracting(x -> x.titulo()).containsExactly("Batido gratis", "10 % en tu mensualidad");
        assertThat(r.siguiente().recompensa().titulo()).isEqualTo("Mes gratis");
        // No usa la sesión: recepción consulta la racha de otro.
        verifyNoInteractions(socioDeSesion);
    }

    @Test
    void elDescuentoVigenteEsElMayorQueAlcanzoConSuRachaActual() {
        when(asistencias.findBySocioUsuarioIdOrderByFechaHoraDesc(SOCIO_ID)).thenReturn(diasSeguidos(16, HOY));
        when(recompensas.findByActivaTrueOrderByDiasAsc()).thenReturn(List.of(
                recompensa(7, "5 % en tu mensualidad", "DESCUENTO", 5),
                recompensa(10, "Batido gratis", "PREMIO", null),
                recompensa(15, "10 % en tu mensualidad", "DESCUENTO", 10),
                recompensa(30, "20 % en tu mensualidad", "DESCUENTO", 20)));

        assertThat(servicio.descuentoVigente(SOCIO_ID)).get()
                .extracting(RecompensaRacha::getPorcentaje).isEqualTo(10);
    }

    @Test
    void sinRachaNoHayDescuento() {
        when(asistencias.findBySocioUsuarioIdOrderByFechaHoraDesc(SOCIO_ID)).thenReturn(List.of());
        when(recompensas.findByActivaTrueOrderByDiasAsc()).thenReturn(List.of(recompensa(1, "5 %", "DESCUENTO", 5)));
        assertThat(servicio.descuentoVigente(SOCIO_ID)).isEmpty();
    }

    @Test
    void elAdminCreaReglasValidas() {
        when(recompensas.existsByDiasAndActivaTrue(anyInt())).thenReturn(false);
        var creada = servicio.crear(new RecompensaRequest(15, " 10 % en tu mensualidad ", null, "descuento", 10, null));
        assertThat(creada.titulo()).isEqualTo("10 % en tu mensualidad");
        assertThat(creada.tipo()).isEqualTo("DESCUENTO");
        assertThat(creada.activa()).isTrue();
        // Un premio no guarda porcentaje aunque lo manden.
        assertThat(servicio.crear(new RecompensaRequest(7, "Batido", null, "PREMIO", 50, true)).porcentaje()).isNull();
    }

    @Test
    void rechazaReglasInvalidasORepetidas() {
        assertThatThrownBy(() -> servicio.crear(new RecompensaRequest(0, "X", null, "PREMIO", null, true))).hasMessageContaining("1 a 365");
        assertThatThrownBy(() -> servicio.crear(new RecompensaRequest(15, " ", null, "PREMIO", null, true))).hasMessageContaining("título");
        assertThatThrownBy(() -> servicio.crear(new RecompensaRequest(15, "X", null, "REGALO", null, true))).hasMessageContaining("tipo");
        assertThatThrownBy(() -> servicio.crear(new RecompensaRequest(15, "X", null, "DESCUENTO", null, true))).hasMessageContaining("porcentaje");
        when(recompensas.existsByDiasAndActivaTrue(15)).thenReturn(true);
        assertThatThrownBy(() -> servicio.crear(new RecompensaRequest(15, "X", null, "PREMIO", null, true)))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("15 días");
        // Inactiva sí se puede guardar con días repetidos (borrador).
        assertThat(servicio.crear(new RecompensaRequest(15, "X", null, "PREMIO", null, false)).activa()).isFalse();
        verify(recompensas, times(1)).save(any());
    }
}
