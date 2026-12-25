package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.Socio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface SocioRepository extends JpaRepository<Socio, UUID> {
    boolean existsByCedula(String cedula);


    // --- Reportes: se cuentan y suman en la base, no cargando tablas completas en memoria ---
    long countBySucursal_Id(UUID sucursalId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from Socio s where s.usuarioId = :id")
    java.util.Optional<Socio> findByIdForUpdate(@org.springframework.data.repository.query.Param("id") UUID id);

    List<Socio> findBySucursal_Id(UUID sucursalId);
}
