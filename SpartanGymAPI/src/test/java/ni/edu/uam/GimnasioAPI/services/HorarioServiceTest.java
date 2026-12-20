package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.DiaEspecialRequest;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.DiaHorario;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.HorarioGeneralRequest;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.DiaEspecial;
import ni.edu.uam.GimnasioAPI.models.HorarioGeneral;
import ni.edu.uam.GimnasioAPI.repositories.DiaEspecialRepository;
import ni.edu.uam.GimnasioAPI.repositories.HorarioGeneralRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Horario general, días especiales y cómo queda cada día del calendario. */
class HorarioServiceTest {

    private static final UUID GIMNASIO = UUID.randomUUID();

    private final HorarioGeneralRepository generales = mock(HorarioGeneralRepository.class);
    private final DiaEspecialRepository especiales = mock(DiaEspecialRepository.class);
    private final HorarioService servicio = new HorarioService(generales, especiales);

    @BeforeEach
    void preparar() {
        TenantContext.setTenant(GIMNASIO);
        when(generales.save(any())).thenAnswer(i -> i.getArgument(0));
        when(especiales.save(any())).thenAnswer(i -> i.getArgument(0));
        when(especiales.findByGimnasioIdAndFechaBetweenOrderByFechaAsc(any(), any(), any())).thenReturn(List.of());
    }

    @AfterEach
    void limpiar() {
        TenantContext.clear();
    }

    /** Lunes a sábado, de 6:00 a 21:00, en diciembre de 2026. */
    private static HorarioGeneral lunesASabado() {
        HorarioGeneral g = new HorarioGeneral();
        g.setDiasSemana("LU,MA,MI,JU,VI,SA");
        g.setHoraApertura(LocalTime.of(6, 0));
        g.setHoraCierre(LocalTime.of(21, 0));
        g.setMeses("2026-12");
        return g;
    }

    private static DiaEspecial especial(LocalDate fecha, boolean cerrado, LocalTime apertura, LocalTime cierre, String nota) {
        DiaEspecial d = new DiaEspecial();
        d.setFecha(fecha);
        d.setCerrado(cerrado);
        d.setHoraApertura(apertura);
        d.setHoraCierre(cierre);
        d.setNota(nota);
        return d;
    }

    @Test
    void elHorarioGeneralAbreLosDiasElegidosEnLosMesesElegidos() {
        HorarioGeneral g = lunesASabado();
        DiaHorario lunes = HorarioService.resolver(LocalDate.of(2026, 12, 21), g, null);
        assertThat(lunes.estado()).isEqualTo("ABIERTO");
        assertThat(lunes.apertura()).isEqualTo("06:00");
        assertThat(lunes.cierre()).isEqualTo("21:00");
        assertThat(lunes.especial()).isFalse();

        assertThat(HorarioService.resolver(LocalDate.of(2026, 12, 20), g, null).estado()).isEqualTo("CERRADO");  // domingo
        assertThat(HorarioService.resolver(LocalDate.of(2027, 1, 4), g, null).estado()).isEqualTo("SIN_HORARIO"); // mes sin horario
        assertThat(HorarioService.resolver(LocalDate.of(2026, 12, 21), null, null).estado()).isEqualTo("SIN_HORARIO");
    }

    @Test
    void elDiaEspecialMandaSobreElGeneral() {
        HorarioGeneral g = lunesASabado();
        LocalDate navidad = LocalDate.of(2026, 12, 25);

        DiaHorario cerrado = HorarioService.resolver(navidad, g, especial(navidad, true, null, null, "Navidad"));
        assertThat(cerrado.estado()).isEqualTo("CERRADO");
        assertThat(cerrado.nota()).isEqualTo("Navidad");
        assertThat(cerrado.especial()).isTrue();

        DiaHorario corto = HorarioService.resolver(navidad, g, especial(navidad, false, LocalTime.of(8, 0), LocalTime.of(12, 0), null));
        assertThat(corto.estado()).isEqualTo("ABIERTO");
        assertThat(corto.apertura()).isEqualTo("08:00");
        assertThat(corto.cierre()).isEqualTo("12:00");

        // Solo una nota: sigue el horario general (un domingo, cerrado; un viernes, abierto).
        DiaHorario soloNota = HorarioService.resolver(navidad, g, especial(navidad, false, null, null, "Clase de spinning a las 6"));
        assertThat(soloNota.estado()).isEqualTo("ABIERTO");
        assertThat(soloNota.apertura()).isEqualTo("06:00");
        assertThat(soloNota.nota()).isEqualTo("Clase de spinning a las 6");
    }

    @Test
    void guardarElGeneralNormalizaDiasHorasYMeses() {
        when(generales.findByGimnasioId(GIMNASIO)).thenReturn(Optional.empty());

        var r = servicio.guardarGeneral(new HorarioGeneralRequest(
                List.of("sa", "LU", "MA", "MI", "JU", "VI"), "6:00 AM", "21:00", List.of("2027-01", "2026-12", "2026-12")));

        assertThat(r.diasSemana()).containsExactly("LU", "MA", "MI", "JU", "VI", "SA");
        assertThat(r.apertura()).isEqualTo("06:00");
        assertThat(r.cierre()).isEqualTo("21:00");
        assertThat(r.meses()).containsExactly("2026-12", "2027-01");
        verify(generales).findByGimnasioId(GIMNASIO);
    }

    @Test
    void elGeneralSeRechazaSinDiasSinMesesOConHorasAlReves() {
        var regla = ReglaNegocioException.class;
        assertThatThrownBy(() -> servicio.guardarGeneral(new HorarioGeneralRequest(List.of(), "06:00", "21:00", List.of("2026-12"))))
                .isInstanceOf(regla).hasMessageContaining("al menos un día");
        assertThatThrownBy(() -> servicio.guardarGeneral(new HorarioGeneralRequest(List.of("LU"), "06:00", "21:00", List.of())))
                .isInstanceOf(regla).hasMessageContaining("al menos un mes");
        assertThatThrownBy(() -> servicio.guardarGeneral(new HorarioGeneralRequest(List.of("LU"), "21:00", "06:00", List.of("2026-12"))))
                .isInstanceOf(regla).hasMessageContaining("después");
        assertThatThrownBy(() -> servicio.guardarGeneral(new HorarioGeneralRequest(List.of("LU"), "06:00", "21:00", List.of("diciembre"))))
                .isInstanceOf(regla).hasMessageContaining("Mes no válido");
        assertThatThrownBy(() -> servicio.guardarGeneral(new HorarioGeneralRequest(List.of("LU"), "a las seis", "21:00", List.of("2026-12"))))
                .isInstanceOf(regla);
        verify(generales, never()).save(any());
    }

    @Test
    void unDiaEspecialSeGuardaYSeEdita() {
        LocalDate dia = LocalDate.of(2026, 12, 24);
        when(especiales.findByGimnasioIdAndFecha(GIMNASIO, dia)).thenReturn(Optional.empty());
        when(generales.findByGimnasioId(GIMNASIO)).thenReturn(Optional.of(lunesASabado()));

        DiaHorario corto = servicio.guardarDia(dia, new DiaEspecialRequest(false, "08:00 AM", "12:00 PM", " Nochebuena "));
        assertThat(corto.estado()).isEqualTo("ABIERTO");
        assertThat(corto.apertura()).isEqualTo("08:00");
        assertThat(corto.cierre()).isEqualTo("12:00");
        assertThat(corto.nota()).isEqualTo("Nochebuena");

        // Editarlo a cerrado reutiliza el mismo día y le quita las horas.
        DiaEspecial existente = especial(dia, false, LocalTime.of(8, 0), LocalTime.of(12, 0), "Nochebuena");
        when(especiales.findByGimnasioIdAndFecha(GIMNASIO, dia)).thenReturn(Optional.of(existente));
        DiaHorario cerrado = servicio.guardarDia(dia, new DiaEspecialRequest(true, "08:00", "12:00", "Nochebuena"));
        assertThat(cerrado.estado()).isEqualTo("CERRADO");
        assertThat(existente.getHoraApertura()).isNull();
        assertThat(existente.isCerrado()).isTrue();
    }

    @Test
    void unDiaEspecialVacioOConHorasMalasSeRechaza() {
        LocalDate dia = LocalDate.of(2026, 12, 24);
        assertThatThrownBy(() -> servicio.guardarDia(dia, new DiaEspecialRequest(false, null, null, "  ")))
                .hasMessageContaining("Marca el día cerrado");
        assertThatThrownBy(() -> servicio.guardarDia(dia, new DiaEspecialRequest(false, "08:00", null, null)))
                .hasMessageContaining("hora de cierre");
        assertThatThrownBy(() -> servicio.guardarDia(dia, new DiaEspecialRequest(false, "12:00", "08:00", null)))
                .hasMessageContaining("después");
        verify(especiales, never()).save(any());
    }

    @Test
    void quitarUnDiaVuelveAlGeneral() {
        LocalDate dia = LocalDate.of(2026, 12, 24);
        DiaEspecial existente = especial(dia, true, null, null, null);
        when(especiales.findByGimnasioIdAndFecha(GIMNASIO, dia)).thenReturn(Optional.of(existente));
        servicio.quitarDia(dia);
        verify(especiales).delete(existente);
    }

    @Test
    void losDiasCerradosIncluyenLosQueNoAbreYLosMarcadosCerrados() {
        when(generales.findByGimnasioId(GIMNASIO)).thenReturn(Optional.of(lunesASabado()));
        LocalDate navidad = LocalDate.of(2026, 12, 25);
        when(especiales.findByGimnasioIdAndFechaBetweenOrderByFechaAsc(eq(GIMNASIO), any(), any()))
                .thenReturn(List.of(especial(navidad, true, null, null, "Navidad")));

        var cerrados = servicio.diasCerrados(LocalDate.of(2026, 12, 19), LocalDate.of(2026, 12, 27));

        // Domingos 20 y 27 (no abre) y el 25 (Navidad).
        assertThat(cerrados).containsExactlyInAnyOrder(
                LocalDate.of(2026, 12, 20), navidad, LocalDate.of(2026, 12, 27));
    }

    @Test
    void elCalendarioDevuelveCadaDiaDelRangoYLimitaElTamano() {
        when(generales.findByGimnasioId(GIMNASIO)).thenReturn(Optional.of(lunesASabado()));
        var r = servicio.horario(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 31));
        assertThat(r.dias()).hasSize(31);
        assertThat(r.general().diasSemana()).hasSize(6);

        assertThatThrownBy(() -> servicio.horario(LocalDate.of(2026, 1, 1), LocalDate.of(2027, 6, 1)))
                .hasMessageContaining("como máximo");
        assertThatThrownBy(() -> servicio.horario(LocalDate.of(2026, 12, 31), LocalDate.of(2026, 12, 1)))
                .hasMessageContaining("antes");
    }
}
