package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.ConfiguracionApp;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ConfiguracionAppRepository extends JpaRepository<ConfiguracionApp, Integer> {

    /**
     * La configuración de un gimnasio. Se filtra por gimnasio a mano: para el superadmin (acceso
     * raíz) Hibernate no filtra, y con varios gimnasios findById encontraría una fila por cada uno.
     */
    Optional<ConfiguracionApp> findByGimnasioIdAndId(UUID gimnasioId, Integer id);
}
