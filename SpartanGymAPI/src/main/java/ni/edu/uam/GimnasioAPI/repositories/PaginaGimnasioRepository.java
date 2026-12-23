package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.PaginaGimnasio;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

/** Sin findAll ni findById sueltos: cada consulta pide el gimnasio y lee solo la columna que hace falta. */
public interface PaginaGimnasioRepository extends Repository<PaginaGimnasio, UUID> {

    @Query("SELECT p.contenidoJson FROM PaginaGimnasio p WHERE p.gimnasioId = :gimnasioId")
    Optional<String> contenidoDe(@Param("gimnasioId") UUID gimnasioId);

    @Query("SELECT p.fotosJson FROM PaginaGimnasio p WHERE p.gimnasioId = :gimnasioId")
    Optional<String> fotosDe(@Param("gimnasioId") UUID gimnasioId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(nativeQuery = true, value = """
            INSERT INTO paginas_gimnasio (gimnasio_id, contenido_json, fotos_json, actualizada_en)
            VALUES (:gimnasioId, :contenido, :fotos, now())
            ON CONFLICT (gimnasio_id) DO UPDATE SET contenido_json = EXCLUDED.contenido_json,
                fotos_json = EXCLUDED.fotos_json, actualizada_en = now()
            """)
    void guardarDelGimnasio(@Param("gimnasioId") UUID gimnasioId, @Param("contenido") String contenido,
                            @Param("fotos") String fotos);
}
