package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.Sucursal;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;
import java.util.List;
import java.util.Optional;

public interface SucursalRepository extends JpaRepository<Sucursal, UUID> {
    List<Sucursal> findByEstadoIgnoreCaseOrderByPrincipalDescNombreAsc(String estado);
    List<Sucursal> findAllByOrderByPrincipalDescNombreAsc();
    Optional<Sucursal> findByPrincipalTrue();
}
