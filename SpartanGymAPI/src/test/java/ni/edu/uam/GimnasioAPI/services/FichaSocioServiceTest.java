package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.dto.FichaSocioResponse;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RachaRecepcion;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RecompensaResponse;
import ni.edu.uam.GimnasioAPI.dto.SocioResponse;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.repositories.AsistenciaRepository;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** HU-07 CA1: la ficha junta datos, membresía vigente y últimas asistencias. */
class FichaSocioServiceTest {

    private final SocioService socios = mock(SocioService.class);
    private final MembresiaSocioRepository membresias = mock(MembresiaSocioRepository.class);
    private final AsistenciaRepository asistencias = mock(AsistenciaRepository.class);
    private final RachaService rachas = mock(RachaService.class);
    private final FichaSocioService servicio = new FichaSocioService(socios, membresias, asistencias, rachas);
    private final UUID socioId = UUID.randomUUID();
    private final LocalDate hoy = LocalDate.of(2026, 12, 3);

    @Test
    void juntaDatosMembresiaYUltimasAsistencias() {
        when(socios.detalle(socioId)).thenReturn(SocioResponse.builder().id(socioId).nombres("Ana").cedula("001-010190-0001A").build());
        when(membresias.findBySocioUsuarioIdAndEstado(socioId, "Activa")).thenReturn(Optional.of(membresia(hoy.minusDays(20), hoy.plusDays(10))));
        when(asistencias.findTop10BySocioUsuarioIdOrderByFechaHoraDesc(socioId))
                .thenReturn(List.of(asistencia(hoy.atTime(7, 30)), asistencia(hoy.minusDays(1).atTime(18, 0))));

        FichaSocioResponse ficha = servicio.ficha(socioId, hoy);

        assertThat(ficha.socio().getNombres()).isEqualTo("Ana");
        assertThat(ficha.membresia().tipo()).isEqualTo("Mensual");
        assertThat(ficha.membresia().fechaInicio()).isEqualTo(hoy.minusDays(20));
        assertThat(ficha.membresia().diasRestantes()).isEqualTo(10);
        assertThat(ficha.ultimasAsistencias()).hasSize(2);
        assertThat(ficha.ultimasAsistencias().get(0).getFechaHora()).isEqualTo(FechaNegocio.enElGimnasio(hoy.atTime(7, 30)));
    }

    @Test
    void laFichaMuestraLaRachaYLasRecompensasAlcanzadas() {
        when(socios.detalle(socioId)).thenReturn(SocioResponse.builder().id(socioId).nombres("Ana").build());
        when(membresias.findBySocioUsuarioIdAndEstado(socioId, "Activa")).thenReturn(Optional.empty());
        when(asistencias.findTop10BySocioUsuarioIdOrderByFechaHoraDesc(socioId)).thenReturn(List.of());
        RecompensaResponse descuento = new RecompensaResponse(UUID.randomUUID(), 15, "10 % en tu mensualidad", null, "DESCUENTO", 10, true);
        when(rachas.rachaDeSocio(socioId)).thenReturn(new RachaRecepcion(16, true, 16, "EPICA", List.of(descuento), null, 1, 3, 0));

        FichaSocioResponse ficha = servicio.ficha(socioId, hoy);

        assertThat(ficha.racha().racha()).isEqualTo(16);
        assertThat(ficha.racha().alcanzadas()).extracting(RecompensaResponse::titulo).containsExactly("10 % en tu mensualidad");
    }

    @Test
    void sinMembresiaActivaLaFichaLoDiceSinFallar() {
        when(socios.detalle(socioId)).thenReturn(SocioResponse.builder().id(socioId).nombres("Ana").build());
        when(membresias.findBySocioUsuarioIdAndEstado(socioId, "Activa")).thenReturn(Optional.empty());
        when(asistencias.findTop10BySocioUsuarioIdOrderByFechaHoraDesc(socioId)).thenReturn(List.of());

        FichaSocioResponse ficha = servicio.ficha(socioId, hoy);

        assertThat(ficha.membresia()).isNull();
        assertThat(ficha.ultimasAsistencias()).isEmpty();
    }

    @Test
    void socioInexistenteResponde404() {
        when(socios.detalle(socioId)).thenThrow(new RecursoNoEncontradoException("Socio no encontrado"));

        assertThatThrownBy(() -> servicio.ficha(socioId, hoy)).isInstanceOf(RecursoNoEncontradoException.class);
    }

    private MembresiaSocio membresia(LocalDate inicio, LocalDate vencimiento) {
        TipoMembresia tipo = new TipoMembresia();
        tipo.setNombre("Mensual");
        MembresiaSocio membresia = new MembresiaSocio();
        membresia.setTipoMembresia(tipo);
        membresia.setFechaInicio(inicio);
        membresia.setFechaVencimiento(vencimiento);
        return membresia;
    }

    private Asistencia asistencia(LocalDateTime fechaHora) {
        Socio socio = new Socio();
        socio.setUsuarioId(socioId);
        socio.setNombres("Ana");
        socio.setApellidos("López");
        Asistencia asistencia = new Asistencia();
        asistencia.setSocio(socio);
        asistencia.setFechaHora(fechaHora);
        return asistencia;
    }
}
