package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.MarcarEjercicioRequest;
import ni.edu.uam.GimnasioAPI.dto.ProgresoSemana;
import ni.edu.uam.GimnasioAPI.models.EjercicioCompletado;
import ni.edu.uam.GimnasioAPI.models.Rutina;
import ni.edu.uam.GimnasioAPI.models.RutinaDetalle;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.EjercicioCompletadoRepository;
import ni.edu.uam.GimnasioAPI.repositories.RutinaRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.util.RangoSemana;
import ni.edu.uam.GimnasioAPI.util.RepartoSemanal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

@Service
@RequiredArgsConstructor
public class EjercicioCompletadoService {

    private final RutinaRepository rutinaRepository;
    private final UsuarioRepository usuarioRepository;
    private final SocioRepository socioRepository;
    private final EjercicioCompletadoRepository ejercicioCompletadoRepository;

    @Transactional(readOnly = true)
    public ProgresoSemana calcularProgreso(Rutina rutina) {
        RangoSemana semana = RangoSemana.deLunesADomingo(FechaNegocio.hoy());

        return progreso(rutina, ejercicioCompletadoRepository
                .findByRutinaIdAndFechaBetween(rutina.getId(), semana.inicio(), semana.fin()));
    }

    /** El de varias rutinas con una sola consulta. */
    @Transactional(readOnly = true)
    public Map<UUID, ProgresoSemana> calcularProgresos(List<Rutina> rutinas) {
        if (rutinas.isEmpty()) {
            return Map.of();
        }
        RangoSemana semana = RangoSemana.deLunesADomingo(FechaNegocio.hoy());
        Map<UUID, List<EjercicioCompletado>> completados = ejercicioCompletadoRepository
                .findByRutinaIdInAndFechaBetween(rutinas.stream().map(Rutina::getId).toList(), semana.inicio(), semana.fin()).stream()
                .collect(Collectors.groupingBy(EjercicioCompletado::getRutinaId));
        return rutinas.stream().collect(Collectors.toMap(Rutina::getId,
                rutina -> progreso(rutina, completados.getOrDefault(rutina.getId(), List.of()))));
    }

    private static ProgresoSemana progreso(Rutina rutina, List<EjercicioCompletado> completados) {
        Map<Long, List<LocalDate>> hechoEn = completados.stream()
                .collect(Collectors.groupingBy(EjercicioCompletado::getEjercicioId,
                        Collectors.mapping(EjercicioCompletado::getFecha, Collectors.toList())));

        // El mismo ejercicio en dos días son dos renglones, y cada uno se cumple por separado. El
        // historial conserva los ejercicios que el entrenador quitó: no cuentan en el avance.
        Set<UUID> cubiertos = rutina.getDetalles().stream()
                .collect(Collectors.groupingBy(detalle -> detalle.getEjercicio().getId()))
                .entrySet().stream()
                .flatMap(deEse -> RepartoSemanal.repartir(deEse.getValue(), RutinaDetalle::getDiaSemana,
                        hechoEn.getOrDefault(deEse.getKey(), List.of())).values().stream())
                .map(RutinaDetalle::getId)
                .collect(Collectors.toSet());

        int planificados = rutina.getDetalles().size();
        double progreso = planificados == 0 ? 0.0 : (double) cubiertos.size() / planificados;

        return new ProgresoSemana(planificados, cubiertos.size(), progreso, cubiertos);
    }

    @Transactional
    public void marcarCompletado(String emailSocio, UUID rutinaId, Long ejercicioId, MarcarEjercicioRequest request) {
        Usuario usuario = usuarioRepository.findByEmail(emailSocio)
                .orElseThrow(() -> new NoAutenticadoException("Usuario no encontrado"));
        Socio socio = socioRepository.findById(usuario.getId())
                .orElseThrow(() -> new AccesoDenegadoException("Perfil de socio no encontrado"));

        Rutina rutina = rutinaRepository.findById(rutinaId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Rutina no encontrada"));

        if (!rutina.getSocio().getUsuarioId().equals(socio.getUsuarioId())) {
            throw new AccessDeniedException("Esta rutina no pertenece al socio autenticado.");
        }

        boolean perteneceARutina = rutina.getDetalles().stream()
                .anyMatch(detalle -> detalle.getEjercicio().getId().equals(ejercicioId));
        if (!perteneceARutina) {
            throw new ReglaNegocioException("Ese ejercicio no pertenece a esta rutina.");
        }

        LocalDate fecha = request.getFecha() != null ? request.getFecha() : FechaNegocio.hoy();

        if (Boolean.TRUE.equals(request.getCompletado())) {
            if (!ejercicioCompletadoRepository.existsByRutinaIdAndEjercicioIdAndFecha(rutinaId, ejercicioId, fecha)) {
                EjercicioCompletado registro = new EjercicioCompletado();
                registro.setRutinaId(rutinaId);
                registro.setEjercicioId(ejercicioId);
                registro.setFecha(fecha);
                ejercicioCompletadoRepository.save(registro);
            }
        } else {
            ejercicioCompletadoRepository.deleteByRutinaIdAndEjercicioIdAndFecha(rutinaId, ejercicioId, fecha);
        }
    }
}
