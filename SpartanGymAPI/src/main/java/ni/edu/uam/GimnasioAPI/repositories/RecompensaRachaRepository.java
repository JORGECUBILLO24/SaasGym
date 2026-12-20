package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.RecompensaRacha;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface RecompensaRachaRepository extends JpaRepository<RecompensaRacha, UUID> {

    List<RecompensaRacha> findAllByOrderByDiasAsc();

    List<RecompensaRacha> findByActivaTrueOrderByDiasAsc();

    boolean existsByDiasAndActivaTrueAndIdNot(Integer dias, UUID id);

    boolean existsByDiasAndActivaTrue(Integer dias);
}
