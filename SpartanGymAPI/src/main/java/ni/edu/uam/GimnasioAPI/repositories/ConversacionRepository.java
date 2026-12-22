package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.Conversacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ConversacionRepository extends JpaRepository<Conversacion, UUID> {
    Optional<Conversacion> findBySocio_UsuarioIdAndActivaTrue(UUID socioId);
    List<Conversacion> findBySocio_UsuarioId(UUID socioId);

    /** Con el socio incluido: el contador lo mira cada 30 segundos y no puede costar una consulta por socio. */
    @Query("select c from Conversacion c join fetch c.socio join fetch c.entrenador "
            + "where c.entrenador.usuarioId = :entrenadorId and c.activa = true")
    List<Conversacion> activasDelEntrenador(@Param("entrenadorId") UUID entrenadorId);
}
