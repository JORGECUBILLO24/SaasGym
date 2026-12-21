package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface GimnasioRepository extends JpaRepository<Gimnasio, UUID> {
    List<Gimnasio> findByEsPlataformaFalse();

    boolean existsByNombreComercialIgnoreCase(String nombreComercial);

    boolean existsByNombreComercialIgnoreCaseAndIdNot(String nombreComercial, UUID id);

    boolean existsBySlugIgnoreCase(String slug);

    /** Hasta que termine la transacción, otra que pida la misma fila espera su turno. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from Gimnasio g where g.id = :id")
    Optional<Gimnasio> bloquearPorId(@Param("id") UUID id);
}
