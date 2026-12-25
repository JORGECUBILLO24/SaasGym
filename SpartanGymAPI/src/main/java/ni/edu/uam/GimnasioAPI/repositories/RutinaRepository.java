package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.Rutina;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface RutinaRepository extends JpaRepository<Rutina, UUID> {
    // Ninguna de estas trae las rutinas quitadas.
    List<Rutina> findByQuitadaEnIsNull();

    List<Rutina> findByQuitadaEnIsNullAndSocio_Sucursal_Id(UUID sucursalId);

    @Query("select r from Rutina r where r.socio.usuarioId = :id and r.quitadaEn is null order by r.fechaAsignacion desc")
    List<Rutina> findBySocioUsuarioIdOrderByFechaAsignacionDesc(@Param("id") UUID socioId);

    @Query("select r from Rutina r where r.entrenador.usuarioId = :id and r.quitadaEn is null order by r.fechaAsignacion desc")
    List<Rutina> findByEntrenadorUsuarioIdOrderByFechaAsignacionDesc(@Param("id") UUID entrenadorId);
}