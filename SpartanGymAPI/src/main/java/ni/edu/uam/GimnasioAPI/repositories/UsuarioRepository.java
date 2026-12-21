package ni.edu.uam.GimnasioAPI.repositories;

import ni.edu.uam.GimnasioAPI.models.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UsuarioRepository extends JpaRepository<Usuario, UUID> {
    Optional<Usuario> findByEmail(String email);

    Optional<Usuario> findByEmailIgnoreCase(String email);

    List<Usuario> findByActivoTrue();

    /** Cuentas activas con ese rol en un gimnasio, sin contar una. El gimnasio va explícito: el superadmin no lo filtra. */
    long countByGimnasioIdAndRol_NombreAndActivoTrueAndIdNot(UUID gimnasioId, String rol, UUID id);
}
