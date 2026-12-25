package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.SucursalDisponibleResponse;
import ni.edu.uam.GimnasioAPI.dto.SucursalRequest;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import ni.edu.uam.GimnasioAPI.util.HorarioSucursal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SucursalService {

    private final SucursalRepository repository;
    private final LimitesPlanService limitesPlan;

    @Transactional(readOnly = true)
    public List<SucursalDisponibleResponse> listarDisponibles() {
        return repository.findByEstadoIgnoreCaseOrderByPrincipalDescNombreAsc("Operativa").stream()
                .map(sucursal -> new SucursalDisponibleResponse(sucursal.getId(), sucursal.getNombre()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Sucursal> listar() {
        return repository.findAllByOrderByPrincipalDescNombreAsc();
    }

    @Transactional
    public Sucursal crear(SucursalRequest request) {
        limitesPlan.exigirLugarParaSucursal();
        Sucursal sucursal = new Sucursal();
        aplicarRequest(sucursal, request, false);
        return repository.save(sucursal);
    }

    @Transactional
    public Sucursal actualizar(UUID id, SucursalRequest request) {
        Sucursal sucursal = repository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada"));
        aplicarRequest(sucursal, request, true);
        return repository.save(sucursal);
    }

    /** Marca esta sucursal como la principal del gimnasio y desmarca la anterior. */
    @Transactional
    public Sucursal marcarPrincipal(UUID id) {
        Sucursal sucursal = repository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada"));
        ni.edu.uam.GimnasioAPI.security.CambiosDePeticion.anotarSobre(sucursal.getNombre());
        desmarcarPrincipalAnterior(sucursal);
        sucursal.setPrincipal(true);
        return repository.save(sucursal);
    }

    @Transactional
    public void eliminar(UUID id) {
        Sucursal sucursal = repository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada"));
        // El gimnasio siempre debe tener una sede principal (la usa el registro y los reportes).
        if (sucursal.isPrincipal()) {
            throw new ConflictoException("No se puede eliminar la sucursal principal. Marca otra como principal primero.");
        }
        repository.delete(sucursal);
    }

    private void aplicarRequest(Sucursal sucursal, SucursalRequest request, boolean actualizacion) {
        sucursal.setNombre(request.getNombre());
        sucursal.setUbicacion(request.getUbicacion());
        sucursal.setTelefono(request.getTelefono());
        sucursal.setCapacidad(request.getCapacidad());
        String[] horario = HorarioSucursal.horario(request.getHorarioApertura(), request.getHorarioCierre());
        sucursal.setHorarioApertura(horario[0]);
        sucursal.setHorarioCierre(horario[1]);
        // Al editar sin mandar días se conservan los que tenía.
        if (!actualizacion || request.getDiasAtencion() != null) {
            sucursal.setDiasAtencion(HorarioSucursal.dias(request.getDiasAtencion()));
        }
        sucursal.setEstado(request.getEstado() == null || request.getEstado().isBlank()
                ? "Operativa" : request.getEstado());

        if (!actualizacion || request.getPrincipal() != null) {
            boolean principal = Boolean.TRUE.equals(request.getPrincipal());
            if (actualizacion && sucursal.isPrincipal() && !principal) {
                throw new ReglaNegocioException("Marca otra sucursal como principal antes de quitarle la marca a esta.");
            }
            if (principal) {
                desmarcarPrincipalAnterior(sucursal);
            }
            sucursal.setPrincipal(principal);
        }
    }

    private void desmarcarPrincipalAnterior(Sucursal nueva) {
        repository.findByPrincipalTrue()
                .filter(actual -> !Objects.equals(actual.getId(), nueva.getId()))
                .ifPresent(actual -> {
                    actual.setPrincipal(false);
                    repository.saveAndFlush(actual);
                });
    }
}
