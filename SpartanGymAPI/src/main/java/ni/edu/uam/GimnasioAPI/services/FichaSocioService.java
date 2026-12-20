package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.AsistenciaResponse;
import ni.edu.uam.GimnasioAPI.dto.FichaSocioResponse;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.repositories.AsistenciaRepository;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

/**
 * HU-07: ficha del socio para recepción. Quién puede pedirla (solo su sucursal) lo decide el
 * controlador con @alcanceSucursal; acá solo se arma la respuesta.
 */
@Service
@RequiredArgsConstructor
public class FichaSocioService {

    private final SocioService socioService;
    private final MembresiaSocioRepository membresiaRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final RachaService rachaService;

    @Transactional(readOnly = true)
    public FichaSocioResponse ficha(UUID socioId) {
        return ficha(socioId, FechaNegocio.hoy());
    }

    FichaSocioResponse ficha(UUID socioId, LocalDate hoy) {
        // detalle() responde 404 si el socio no existe en este gimnasio.
        var socio = socioService.detalle(socioId);
        FichaSocioResponse.Membresia membresia = membresiaRepository.findBySocioUsuarioIdAndEstado(socioId, "Activa")
                .map(m -> membresia(m, hoy))
                .orElse(null);
        var asistencias = asistenciaRepository.findTop10BySocioUsuarioIdOrderByFechaHoraDesc(socioId).stream()
                .map(AsistenciaResponse::desde)
                .toList();
        return new FichaSocioResponse(socio, membresia, asistencias, rachaService.rachaDeSocio(socioId));
    }

    private static FichaSocioResponse.Membresia membresia(MembresiaSocio m, LocalDate hoy) {
        long dias = m.getFechaVencimiento() == null ? 0 : Math.max(0, ChronoUnit.DAYS.between(hoy, m.getFechaVencimiento()));
        return new FichaSocioResponse.Membresia(
                m.getTipoMembresia() != null ? m.getTipoMembresia().getNombre() : null,
                m.getFechaInicio(),
                m.getFechaVencimiento(),
                dias);
    }
}
