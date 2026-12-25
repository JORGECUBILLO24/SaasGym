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

    /** Cuentas activas con ese rol en un gimnasio, sin contar una. El gimnasio va explícito. */
    /** Los que administran sin un puesto que los limite. */
    @org.springframework.data.jpa.repository.Query("SELECT COUNT(u) FROM Usuario u WHERE u.gimnasioId = :gimnasioId AND u.id <> :id "
            + "AND u.activo = true AND u.rol.nombre = 'ROLE_ADMIN' "
            + "AND NOT EXISTS (SELECT 1 FROM Personal p WHERE p.usuarioId = u.id AND p.puestoId IS NOT NULL)")
    long contarOtrosAdministradoresSinPuesto(@org.springframework.data.repository.query.Param("gimnasioId") UUID gimnasioId,
                                             @org.springframework.data.repository.query.Param("id") UUID id);
}
