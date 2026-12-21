package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.RecordPersonal;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.ResumenEjercicio;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.ResumenResponse;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SerieAnotada;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SesionDeEjercicio;
import ni.edu.uam.GimnasioAPI.models.SerieEntrenamiento;
import ni.edu.uam.GimnasioAPI.models.SesionEntrenamiento;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.SerieEntrenamientoRepository;
import ni.edu.uam.GimnasioAPI.repositories.SerieEntrenamientoRepository.UltimaSesion;
import ni.edu.uam.GimnasioAPI.repositories.SesionEntrenamientoRepository;
import org.springframework.data.domain.Limit;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Lo que el socio ve de su historial: la última vez, el récord y las sesiones de un ejercicio. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LecturaEntrenamientoService {

    private static final int MAXIMO_SESIONES = 50;
    /** Sin fecha tope: cualquier sesión es anterior. */
    private static final LocalDate SIN_TOPE = LocalDate.of(9999, 12, 31);

    private final SocioDeSesion socioDeSesion;
    private final SesionEntrenamientoRepository sesiones;
    private final SerieEntrenamientoRepository series;

    /** Un ejercicio dentro de una sesión. */
    private record Clave(UUID sesionId, Long ejercicioId) {
    }

    public ResumenResponse resumen(Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        List<UltimaSesion> ultimas = series.ultimasSesiones(socio.getGimnasioId(), socio.getUsuarioId());
        if (ultimas.isEmpty()) {
            return new ResumenResponse(List.of());
        }
        Map<Clave, List<SerieAnotada>> hechas = seriesDe(socio,
                ultimas.stream().map(UltimaSesion::getSesionId).collect(Collectors.toSet()),
                ultimas.stream().map(UltimaSesion::getEjercicioId).toList());
        Map<Long, RecordPersonal> records = series.records(socio.getGimnasioId(), socio.getUsuarioId()).stream()
                .collect(Collectors.toMap(SerieEntrenamientoRepository.Record::getEjercicioId, record -> new RecordPersonal(
                        record.getSerieId(), record.getPesoKg(), record.getRepeticiones(), record.getFecha())));
        return new ResumenResponse(ultimas.stream().map(ultima -> new ResumenEjercicio(ultima.getEjercicioId(),
                new SesionDeEjercicio(ultima.getSesionId(), ultima.getFecha(),
                        hechas.getOrDefault(new Clave(ultima.getSesionId(), ultima.getEjercicioId()), List.of())),
                records.get(ultima.getEjercicioId()))).toList());
    }

    public List<SesionDeEjercicio> historial(Long ejercicioId, LocalDate antesDe, int limite, Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        List<SesionEntrenamiento> encontradas = sesiones.conEjercicio(socio.getUsuarioId(), ejercicioId,
                antesDe == null ? SIN_TOPE : antesDe, Limit.of(Math.min(Math.max(limite, 1), MAXIMO_SESIONES)));
        if (encontradas.isEmpty()) {
            return List.of();
        }
        Map<Clave, List<SerieAnotada>> hechas = seriesDe(socio,
                encontradas.stream().map(SesionEntrenamiento::getId).toList(), List.of(ejercicioId));
        return encontradas.stream().map(sesion -> new SesionDeEjercicio(sesion.getId(), sesion.getFecha(),
                hechas.getOrDefault(new Clave(sesion.getId(), ejercicioId), List.of()))).toList();
    }

    private Map<Clave, List<SerieAnotada>> seriesDe(Socio socio, Collection<UUID> deSesiones, Collection<Long> deEjercicios) {
        return series.findBySocioIdAndSesionIdInAndEjercicioIdInAndEliminadaFalseOrderByNumeroAscRealizadaEnAscIdAsc(
                socio.getUsuarioId(), deSesiones, deEjercicios).stream().collect(Collectors.groupingBy(
                serie -> new Clave(serie.getSesionId(), serie.getEjercicioId()),
                Collectors.mapping(LecturaEntrenamientoService::anotada, Collectors.toList())));
    }

    private static SerieAnotada anotada(SerieEntrenamiento serie) {
        return new SerieAnotada(serie.getId(), serie.getNumero(), serie.getPesoKg(), serie.getRepeticiones(), serie.getRevision());
    }
}
