package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.SucursalDisponibleResponse;
import ni.edu.uam.GimnasioAPI.dto.SucursalRequest;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class SucursalService {

    private final SucursalRepository repository;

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

    @Transactional
    public void eliminar(UUID id) {
        repository.deleteById(id);
    }

    private void aplicarRequest(Sucursal sucursal, SucursalRequest request, boolean actualizacion) {
        sucursal.setNombre(request.getNombre());
        sucursal.setUbicacion(request.getUbicacion());
        sucursal.setTelefono(request.getTelefono());
        sucursal.setCapacidad(request.getCapacidad());
        sucursal.setHorarioApertura(request.getHorarioApertura());
        sucursal.setHorarioCierre(request.getHorarioCierre());
        sucursal.setEstado(request.getEstado() == null || request.getEstado().isBlank()
                ? "Operativa" : request.getEstado());

        if (!actualizacion || request.getPrincipal() != null) {
            boolean principal = Boolean.TRUE.equals(request.getPrincipal());
            if (principal) {
                repository.findByPrincipalTrue()
                        .filter(actual -> !Objects.equals(actual.getId(), sucursal.getId()))
                        .ifPresent(actual -> {
                            actual.setPrincipal(false);
                            repository.saveAndFlush(actual);
                        });
            }
            sucursal.setPrincipal(principal);
        }
    }
}
