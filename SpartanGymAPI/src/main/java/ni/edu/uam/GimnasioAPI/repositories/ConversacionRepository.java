package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.Conversacion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversacionRepository extends JpaRepository<Conversacion, UUID> {
    Optional<Conversacion> findBySocio_UsuarioIdAndActivaTrue(UUID socioId);
    List<Conversacion> findBySocio_UsuarioId(UUID socioId);
    List<Conversacion> findByEntrenador_UsuarioIdAndActivaTrue(UUID entrenadorId);
}
