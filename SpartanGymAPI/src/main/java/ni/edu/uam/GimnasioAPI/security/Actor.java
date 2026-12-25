package ni.edu.uam.GimnasioAPI.security;

import org.springframework.security.core.context.SecurityContextHolder;

/** Quién está haciendo el cambio, para dejarlo anotado. */
public final class Actor {

    private Actor() {
    }

    /** Su correo, o null si lo hace el sistema. */
    public static String correo() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getName();
    }
}
