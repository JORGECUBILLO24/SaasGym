package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.util.EstadoAccesoSocio;

import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.DashboardResponse;
import ni.edu.uam.GimnasioAPI.dto.ProgresoSemana;
import ni.edu.uam.GimnasioAPI.models.ControlBiometrico;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Rutina;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.ControlBiometricoRepository;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.RutinaRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DashboardService {

    private final SocioRepository socioRepository;
    private final MembresiaSocioRepository membresiaRepository;
    private final ControlBiometricoRepository controlRepository;
    private final RutinaRepository rutinaRepository;
    private final EjercicioCompletadoService ejercicioCompletadoService;

    // Transacción de lectura: con open-in-view apagado, sin ella r.getDetalles() (perezosa)
    // lanzaba LazyInitializationException y el inicio del socio fallaba si tenía una rutina.
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    public DashboardResponse obtenerDashboardInicio(UUID socioId) {
        DashboardResponse response = new DashboardResponse();

        // 1. Datos del Socio
        Socio socio = socioRepository.findById(socioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
        response.setNombreCompleto(socio.getNombres() + " " + socio.getApellidos());

        // 2. Estado de Membresía
        Optional<MembresiaSocio> membresiaActiva = membresiaRepository.findBySocioUsuarioIdAndEstado(socioId, "Activa");
        response.setEstadoAcceso(EstadoAccesoSocio.visible(socio.getEstadoAcceso(), membresiaActiva.orElse(null),
                membresiaActiva.isPresent() || membresiaRepository.existsBySocioUsuarioId(socioId)));
        if (membresiaActiva.isPresent()) {
            response.setTipoMembresia(membresiaActiva.get().getTipoMembresia().getNombre());
            response.setFechaVencimiento(membresiaActiva.get().getFechaVencimiento());
        } else {
            response.setTipoMembresia("Sin Membresía Activa");
        }

        // 3. Último Progreso Físico
        List<ControlBiometrico> historial = controlRepository.findBySocioUsuarioIdOrderByFechaRegistroAsc(socioId);
        if (!historial.isEmpty()) {
            // Obtenemos el último de la lista
            ControlBiometrico ultimo = historial.get(historial.size() - 1);
            response.setUltimoPesoKg(ultimo.getPesoKg());
            response.setNotasMedidas(ultimo.getMedidasNotas());
        }

        // 4. Rutina Asignada (Optimizada en Base de Datos)
        List<Rutina> rutinasDelSocio = Rutina.vigentesPrimero(rutinaRepository.findBySocioUsuarioIdOrderByFechaAsignacionDesc(socioId));

        if (!rutinasDelSocio.isEmpty()) {
            Rutina r = rutinasDelSocio.get(0); // La vigente más reciente
            response.setObjetivoRutina(r.getObjetivo());
            response.setNombreEntrenador(r.getEntrenador().getNombres() + " " + r.getEntrenador().getApellidos());
            response.setTotalEjercicios(r.getDetalles().size());

            ProgresoSemana progresoSemana = ejercicioCompletadoService.calcularProgreso(r);
            response.setProgresoSemana(progresoSemana.progreso());
            response.setCompletadosSemana(progresoSemana.completados());
            response.setPlanificadosSemana(progresoSemana.planificados());
        } else {
            response.setObjetivoRutina("Sin rutina asignada");
            response.setNombreEntrenador("N/A");
            response.setTotalEjercicios(0);
            response.setProgresoSemana(0.0);
            response.setCompletadosSemana(0);
            response.setPlanificadosSemana(0);
        }

        return response;
    }
}
