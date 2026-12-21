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

    /**
     * Guarda la configuración de UN gimnasio. Todas las filas tienen id = 1 (una por gimnasio) y
     * la entidad solo conoce ese id: el UPDATE de Hibernate salía sin el gimnasio y alcanzaba las
     * filas de todos, así que se abortaba con "Duplicate identifier". Aquí el gimnasio va siempre.
     */
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query(nativeQuery = true, value = """
            INSERT INTO configuracion_app (gimnasio_id, id, configuracion_json, fecha_actualizacion)
            VALUES (:gimnasioId, :id, :json, now())
            ON CONFLICT (gimnasio_id, id)
            DO UPDATE SET configuracion_json = EXCLUDED.configuracion_json, fecha_actualizacion = now()
            """)
    void guardarDelGimnasio(@org.springframework.data.repository.query.Param("gimnasioId") UUID gimnasioId,
                            @org.springframework.data.repository.query.Param("id") Integer id,
                            @org.springframework.data.repository.query.Param("json") String json);
}
