package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.MensajeConversacion;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface MensajeConversacionRepository extends JpaRepository<MensajeConversacion, UUID> {
    List<MensajeConversacion> findByConversacion_IdAndEnviadoEnAfterOrderByEnviadoEnAsc(UUID conversacionId, Instant despues);
    List<MensajeConversacion> findByConversacion_IdOrderByEnviadoEnDesc(UUID conversacionId, Pageable pageable);
    List<MensajeConversacion> findByConversacion_IdAndAutor_IdNotAndLeidoEnIsNull(UUID conversacionId, UUID autorId);
    List<MensajeConversacion> findByConversacion_IdAndIdInAndAutor_IdNotAndLeidoEnIsNull(UUID conversacionId, Collection<UUID> ids, UUID autorId);
    long countByConversacion_IdInAndAutor_IdNotAndLeidoEnIsNull(List<UUID> conversacionIds, UUID autorId);
}
