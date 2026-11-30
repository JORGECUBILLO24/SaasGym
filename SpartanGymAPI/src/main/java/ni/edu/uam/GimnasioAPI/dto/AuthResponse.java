package ni.edu.uam.GimnasioAPI.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class AuthResponse {
    private String id;
    private String token;
    private String email;
    private String rol;
    /** true: la contraseña es temporal y el cliente debe pedir el cambio antes de seguir. */
    private Boolean debeCambiarPassword;
}
