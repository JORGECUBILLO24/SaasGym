package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.DemasiadosIntentosException;
import ni.edu.uam.GimnasioAPI.exceptions.NoAutenticadoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.LimitadorIntentos;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * Cambiar el correo propio exige la contraseña actual: el correo es el usuario de inicio de sesión
 * y a él llegan los enlaces para restablecer la contraseña, así que una sesión robada no debe
 * bastar para quedarse con la cuenta.
 *
 * <p>Se llama desde el controlador y FUERA de la transacción que guarda el perfil: si los fallos se
 * contaran dentro, el error los desharía y se podría adivinar la contraseña sin límite.
 */
@Component
@RequiredArgsConstructor
public class ConfirmacionCambioCorreo {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final LimitadorIntentos limitador;

    /**
     * No hace nada si el correo no cambia.
     *
     * @param correoSesion   correo con el que la persona inició sesión
     * @param correoNuevo    el que manda el formulario; null o vacío si no lo manda
     * @param passwordActual null en las versiones anteriores de la app y del web
     */
    public void exigir(String correoSesion, String correoNuevo, String passwordActual) {
        if (correoNuevo == null || correoNuevo.isBlank() || correoNuevo.trim().equalsIgnoreCase(correoSesion)) {
            return;
        }
        if (passwordActual == null || passwordActual.isBlank()) {
            throw new ReglaNegocioException("Para cambiar tu correo escribe tu contraseña actual. "
                    + "Si no ves ese campo, actualiza la aplicación o recarga la página.");
        }
        // Mismo contador que /api/auth/cambiar-password: no se ganan intentos alternando las dos vías.
        String clave = "cambiar-password:" + LimitadorIntentos.normalizarEmail(correoSesion);
        limitador.verificar(clave, LimitadorIntentos.FALLOS_DE_PASSWORD);
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(correoSesion)
                .orElseThrow(() -> new NoAutenticadoException("Inicia sesión de nuevo."));
        if (!ValidacionCuenta.passwordProcesable(passwordActual)
                || !passwordEncoder.matches(passwordActual, usuario.getPasswordHash())) {
            contarFallo(clave);
            throw new ReglaNegocioException("La contraseña actual no es correcta.");
        }
        limitador.reiniciar(clave);
    }

    private void contarFallo(String clave) {
        try {
            limitador.registrar(clave, LimitadorIntentos.FALLOS_DE_PASSWORD);
        } catch (DemasiadosIntentosException ignorada) {
            // Ya estaba al límite: el próximo intento recibirá el 429.
        }
    }
}
