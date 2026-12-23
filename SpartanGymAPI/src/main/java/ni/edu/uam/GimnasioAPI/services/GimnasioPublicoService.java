package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.GimnasioPublicoResponse;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.DiaHorario;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import ni.edu.uam.GimnasioAPI.repositories.TipoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Comparator;
import java.util.List;

/** Los datos de la página pública de un gimnasio (/g/:slug). El gimnasio lo pone TenantContextFilter. */
@Service
@RequiredArgsConstructor
public class GimnasioPublicoService {

    private final TipoMembresiaRepository planRepository;
    private final SucursalRepository sucursalRepository;
    private final HorarioService horarioService;

    @Transactional(readOnly = true)
    public GimnasioPublicoResponse obtener() {
        return new GimnasioPublicoResponse(planes(), horario(), sucursales());
    }

    private List<GimnasioPublicoResponse.Plan> planes() {
        return planRepository.findAll().stream()
                .sorted(Comparator.comparing(TipoMembresia::getDuracionDias)
                        .thenComparing(TipoMembresia::getPrecio)
                        .thenComparing(TipoMembresia::getNombre))
                .map(plan -> new GimnasioPublicoResponse.Plan(plan.getNombre(), plan.getPrecio(), plan.getDuracionDias()))
                .toList();
    }

    private GimnasioPublicoResponse.Horario horario() {
        LocalDateTime ahora = FechaNegocio.ahora();
        LocalDate hoy = ahora.toLocalDate();
        LocalDate lunes = hoy.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        List<DiaHorario> semana = horarioService.horario(lunes, lunes.plusDays(6)).dias();
        if (semana.stream().allMatch(dia -> HorarioService.SIN_HORARIO.equals(dia.estado()))) {
            return null;
        }
        DiaHorario deHoy = semana.get(hoy.getDayOfWeek().getValue() - 1);
        // Las notas de los días especiales se quedan fuera: el admin las escribió para sus socios.
        return new GimnasioPublicoResponse.Horario(hoy, abierto(deHoy, ahora.toLocalTime()), semana.stream()
                .map(dia -> new GimnasioPublicoResponse.Dia(dia.fecha(), dia.estado(), dia.apertura(), dia.cierre()))
                .toList());
    }

    private static boolean abierto(DiaHorario dia, LocalTime hora) {
        return HorarioService.ABIERTO.equals(dia.estado())
                && !hora.isBefore(LocalTime.parse(dia.apertura()))
                && hora.isBefore(LocalTime.parse(dia.cierre()));
    }

    /** Las mismas que se ofrecen al registrarse: solo las que están operando. */
    private List<GimnasioPublicoResponse.Sede> sucursales() {
        return sucursalRepository.findByEstadoIgnoreCaseOrderByPrincipalDescNombreAsc("Operativa").stream()
                .map(sede -> new GimnasioPublicoResponse.Sede(sede.getNombre(), sede.getUbicacion(), sede.getTelefono()))
                .toList();
    }
}
