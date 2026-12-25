package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.GimnasioPublicoResponse;
import ni.edu.uam.GimnasioAPI.dto.PaginaGimnasioDto;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.DiaHorario;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.repositories.PaginaGimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import ni.edu.uam.GimnasioAPI.repositories.TipoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ModuloPlan;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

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
    private final PaginaGimnasioRepository paginaRepository;
    private final ObjectMapper objectMapper;
    private final LimitesPlanService limitesPlan;

    /** Lo que el gimnasio escondió no sale de aquí: no basta con que la web no lo pinte. */
    @Transactional(readOnly = true)
    public GimnasioPublicoResponse obtener() {
        PaginaGimnasioDto.Pagina editada = editada();
        if (editada == null) {
            return new GimnasioPublicoResponse(planes(List.of()), horario(), sucursales(), null);
        }
        PaginaGimnasioDto.Mostrar mostrar = editada.mostrar();
        boolean contacto = mostrar.contacto();
        return new GimnasioPublicoResponse(
                mostrar.planes() ? planes(editada.planesOcultos()) : List.of(),
                mostrar.horario() ? horario() : null,
                mostrar.sucursales() ? sucursales() : List.of(),
                new GimnasioPublicoResponse.Pagina(editada.estilo(), editada.titulo(), editada.descripcion(),
                        contacto ? editada.whatsapp() : "", contacto ? editada.facebook() : "",
                        contacto ? editada.instagram() : "", mostrar.sucursales() ? editada.mapa() : "", contacto,
                        editada.fotoPrincipal() != null,
                        mostrar.galeria() ? editada.galeria().stream().map(PaginaGimnasioDto.Foto::nombre).toList() : List.of()));
    }

    @Transactional(readOnly = true)
    public GimnasioPublicoResponse.Fotos fotos() {
        PaginaGimnasioDto.Pagina editada = editada();
        GimnasioPublicoResponse.Fotos fotos = editada == null ? null : paginaRepository.fotosDe(TenantContext.requireTenantId())
                .map(json -> objectMapper.readValue(json, GimnasioPublicoResponse.Fotos.class)).orElse(null);
        if (fotos == null) {
            return new GimnasioPublicoResponse.Fotos(null, List.of());
        }
        return editada.mostrar().galeria() ? fotos : new GimnasioPublicoResponse.Fotos(fotos.principal(), List.of());
    }

    /** Sin ese módulo la página sigue, porque por ella se entra, pero con el diseño básico. */
    private PaginaGimnasioDto.Pagina editada() {
        if (!limitesPlan.incluye(ModuloPlan.PAGINA)) {
            return null;
        }
        return paginaRepository.contenidoDe(TenantContext.requireTenantId())
                .map(json -> objectMapper.readValue(json, PaginaGimnasioDto.Pagina.class)).orElse(null);
    }

    private List<GimnasioPublicoResponse.Plan> planes(List<Integer> ocultos) {
        return planesConId().stream().filter(plan -> !ocultos.contains(plan.id()))
                .map(plan -> new GimnasioPublicoResponse.Plan(plan.nombre(), plan.precio(), plan.duracionDias()))
                .toList();
    }

    List<PaginaGimnasioDto.Plan> planesConId() {
        return planRepository.findAll().stream()
                .sorted(Comparator.comparing(TipoMembresia::getDuracionDias)
                        .thenComparing(TipoMembresia::getPrecio)
                        .thenComparing(TipoMembresia::getNombre))
                .map(plan -> new PaginaGimnasioDto.Plan(plan.getId(), plan.getNombre(), plan.getPrecio(), plan.getDuracionDias()))
                .toList();
    }

    GimnasioPublicoResponse.Horario horario() {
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
    List<GimnasioPublicoResponse.Sede> sucursales() {
        return sucursalRepository.findByEstadoIgnoreCaseOrderByPrincipalDescNombreAsc("Operativa").stream()
                .map(sede -> new GimnasioPublicoResponse.Sede(sede.getNombre(), sede.getUbicacion(), sede.getTelefono()))
                .toList();
    }
}
