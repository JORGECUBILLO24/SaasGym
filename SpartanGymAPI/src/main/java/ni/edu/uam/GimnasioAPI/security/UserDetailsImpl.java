package ni.edu.uam.GimnasioAPI.security;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import jakarta.annotation.Nonnull;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;

@Getter
@RequiredArgsConstructor
public class UserDetailsImpl implements UserDetails {

    private final Usuario usuario;

    @Override
    @Nonnull
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(usuario.nombreRol()));
    }

    @Override
    @Nonnull
    public String getPassword() {
        return usuario.getPasswordHash();
    }

    @Override
    @Nonnull
    public String getUsername() {
        return usuario.getEmail();
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    /**
     * En la plataforma solo sirven las cuentas superadmin. Cualquier otra que apareciera ahí no puede
     * iniciar sesión ni seguir con una abierta: el login y el filtro del token miran esto.
     */
    @Override
    public boolean isEnabled() {
        boolean ajenaALaPlataforma = Gimnasio.PLATAFORMA_ID.equals(usuario.getGimnasioId())
                && !"ROLE_SUPERADMIN".equals(usuario.nombreRol());
        return Boolean.TRUE.equals(usuario.getActivo()) && !ajenaALaPlataforma;
    }
}