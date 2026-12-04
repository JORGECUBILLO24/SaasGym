package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.Personal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface PersonalRepository extends JpaRepository<Personal, UUID> {
    List<Personal> findBySucursal_IdAndUsuario_ActivoTrueAndUsuario_Rol_Nombre(
            UUID sucursalId, String nombreRol);
}