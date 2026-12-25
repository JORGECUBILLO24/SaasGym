package ni.edu.uam.GimnasioAPI.controllers;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.*;
import ni.edu.uam.GimnasioAPI.exceptions.DemasiadosIntentosException;
import ni.edu.uam.GimnasioAPI.exceptions.NoAutenticadoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.exceptions.SegundoFactorException;
import ni.edu.uam.GimnasioAPI.security.CookieSesion;
import ni.edu.uam.GimnasioAPI.security.LimitadorIntentos;
import ni.edu.uam.GimnasioAPI.security.LimitadorIntentos.Regla;
import ni.edu.uam.GimnasioAPI.services.AuthService;
import ni.edu.uam.GimnasioAPI.services.GoogleLoginService;
import ni.edu.uam.GimnasioAPI.services.PasswordResetService;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    // Fallos de contraseña por cuenta: 8 en 15 minutos y hay que esperar (nunca un bloqueo fijo).
    static final Regla LOGIN_CUENTA = LimitadorIntentos.FALLOS_DE_PASSWORD;
    // Por IP es amplio: todos los usuarios del web salen por las mismas IPs de Vercel.
    static final Regla LOGIN_IP = new Regla(300, 5 * 60);
    static final Regla GOOGLE_IP = new Regla(60, 5 * 60);
    static final Regla REGISTRO_IP = new Regla(20, 60 * 60);
    static final Regla RECUPERAR_CUENTA = new Regla(3, 15 * 60);
    static final Regla RECUPERAR_IP = new Regla(30, 15 * 60);
    static final Regla RESTABLECER_IP = new Regla(30, 15 * 60);
    static final Regla VERIFICAR_CUENTA = new Regla(10, 15 * 60);
    static final Regla VERIFICAR_IP = new Regla(60, 15 * 60);
    static final Regla REENVIAR_CUENTA = new Regla(5, 60 * 60);

    private final AuthService authService;
    private final PasswordResetService passwordResetService;
    private final GoogleLoginService googleLoginService;
    private final LimitadorIntentos limitador;
    private final CookieSesion cookieSesion;

    /**
     * La misma puerta para los gimnasios y para la plataforma, con los mismos límites de intentos.
     * En cuál se busca la cuenta lo decide TenantContextFilter según la ruta.
     */
    @PostMapping({"/login", "/plataforma/login"})
    public ResponseEntity<AuthResponse> login(@RequestBody LoginRequest request,
                                              HttpServletRequest http, HttpServletResponse respuesta) {
        String claveCuenta = "login:" + LimitadorIntentos.normalizarEmail(request.getEmail());
        limitador.registrar("login-ip:" + LimitadorIntentos.ipCliente(http), LOGIN_IP);
        limitador.verificar(claveCuenta, LOGIN_CUENTA);

        AuthResponse sesion;
        try {
            sesion = authService.login(request);
        } catch (AuthenticationException e) {
            contarFallo(claveCuenta, LOGIN_CUENTA);
            throw e;
        } catch (SegundoFactorException e) {
            if (e.esIncorrecto()) {
                contarFallo(claveCuenta, LOGIN_CUENTA);
            }
            throw e;
        }
        limitador.reiniciar(claveCuenta);
        return ResponseEntity.ok(entregarSesion(sesion, http, respuesta));
    }

    public record GoogleCredential(String credential) {}

    @PostMapping("/google")
    public ResponseEntity<AuthResponse> google(@RequestBody GoogleCredential request,
                                               HttpServletRequest http, HttpServletResponse respuesta) {
        limitador.registrar("google-ip:" + LimitadorIntentos.ipCliente(http), GOOGLE_IP);
        return ResponseEntity.ok(entregarSesion(googleLoginService.login(request.credential()), http, respuesta));
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@RequestBody RegisterRequest request,
                                                 HttpServletRequest http, HttpServletResponse respuesta) {
        limitador.registrar("registro-ip:" + LimitadorIntentos.ipCliente(http), REGISTRO_IP);
        // Sin sesión abierta es la persona creando su cuenta: debe confirmar su correo con un código.
        boolean autoRegistro = !haySesionAbierta();
        AuthResponse creado = authService.register(request, autoRegistro);
        if (autoRegistro) {
            return ResponseEntity.ok(creado);
        }
        // Recepción y administración registran socios desde el panel con este mismo endpoint.
        // Si ya hay una sesión abierta, NO se reemplaza por la del socio nuevo: antes la cookie
        // del empleado quedaba pisada y el panel pasaba a operar como el socio.
        if (haySesionAbierta()) {
            return ResponseEntity.ok(AuthResponse.builder()
                    .id(creado.getId())
                    .email(creado.getEmail())
                    .rol(creado.getRol())
                    .build());
        }
        return ResponseEntity.ok(entregarSesion(creado, http, respuesta));
    }

    private static boolean haySesionAbierta() {
        Authentication actual = SecurityContextHolder.getContext().getAuthentication();
        return actual != null && actual.isAuthenticated() && !(actual instanceof AnonymousAuthenticationToken);
    }

    /** Cambio de la propia contraseña; es el único camino si la actual es temporal. */
    @PostMapping("/cambiar-password")
    public ResponseEntity<AuthResponse> cambiarPassword(@RequestBody CambiarPasswordPropiaRequest request,
                                                        HttpServletRequest http, HttpServletResponse respuesta) {
        if (!haySesionAbierta()) {
            throw new NoAutenticadoException("Inicia sesión para cambiar tu contraseña.");
        }
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        String claveCuenta = "cambiar-password:" + LimitadorIntentos.normalizarEmail(email);
        limitador.verificar(claveCuenta, LOGIN_CUENTA);
        AuthResponse sesion;
        try {
            sesion = authService.cambiarPasswordPropia(email, request.passwordActual(), request.passwordNueva());
        } catch (ReglaNegocioException e) {
            contarFallo(claveCuenta, LOGIN_CUENTA);
            throw e;
        }
        limitador.reiniciar(claveCuenta);
        return ResponseEntity.ok(entregarSesion(sesion, http, respuesta));
    }

    /** Cierra la sesión del panel web: borra la cookie. La app solo descarta su token. */
    @PostMapping("/logout")
    public ResponseEntity<MensajeResponse> logout(HttpServletResponse respuesta) {
        cookieSesion.borrar(respuesta);
        return ResponseEntity.ok(new MensajeResponse("Sesión cerrada."));
    }

    public record VerificarCorreoRequest(String email, String codigo) {}

    public record ReenviarCodigoRequest(String email) {}

    /** Confirma el correo de una cuenta nueva con el código de 6 dígitos y abre la sesión. */
    @PostMapping("/verificar-correo")
    public ResponseEntity<AuthResponse> verificarCorreo(@RequestBody VerificarCorreoRequest request,
                                                        HttpServletRequest http, HttpServletResponse respuesta) {
        limitador.registrar("verificar-ip:" + LimitadorIntentos.ipCliente(http), VERIFICAR_IP);
        limitador.registrar("verificar:" + LimitadorIntentos.normalizarEmail(request.email()), VERIFICAR_CUENTA);
        return ResponseEntity.ok(entregarSesion(authService.verificarCorreo(request.email(), request.codigo()), http, respuesta));
    }

    /** Envía un código nuevo. Responde igual exista o no la cuenta, para no revelar correos. */
    @PostMapping("/reenviar-codigo")
    public ResponseEntity<MensajeResponse> reenviarCodigo(@RequestBody ReenviarCodigoRequest request, HttpServletRequest http) {
        limitador.registrar("reenviar-ip:" + LimitadorIntentos.ipCliente(http), RECUPERAR_IP);
        limitador.registrar("reenviar:" + LimitadorIntentos.normalizarEmail(request.email()), REENVIAR_CUENTA);
        authService.reenviarCodigo(request.email());
        return ResponseEntity.ok(new MensajeResponse("Si la cuenta está pendiente de confirmar, te enviamos un código nuevo."));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<MensajeResponse> solicitarRestablecimiento(@Valid @RequestBody SolicitarRestablecimientoRequest request,
                                                                     HttpServletRequest http) {
        // El límite se aplica igual exista o no el correo, para no revelar cuáles están registrados.
        limitador.registrar("recuperar-ip:" + LimitadorIntentos.ipCliente(http), RECUPERAR_IP);
        limitador.registrar("recuperar:" + LimitadorIntentos.normalizarEmail(request.getEmail()), RECUPERAR_CUENTA);
        passwordResetService.solicitarRestablecimiento(request.getEmail());
        return ResponseEntity.ok(new MensajeResponse("Si el correo está registrado, enviaremos un enlace seguro para restablecer la contraseña."));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<MensajeResponse> restablecerPassword(@Valid @RequestBody RestablecerPasswordRequest request,
                                                               HttpServletRequest http) {
        limitador.registrar("restablecer-ip:" + LimitadorIntentos.ipCliente(http), RESTABLECER_IP);
        passwordResetService.restablecerPassword(request.getToken(), request.getPassword());
        return ResponseEntity.ok(new MensajeResponse("Contraseña actualizada correctamente."));
    }

    /**
     * El panel web recibe la sesión en una cookie HttpOnly y el token NO va en el cuerpo, para
     * que ningún script de la página pueda leerlo. La app Android sigue recibiéndolo en el cuerpo.
     */
    private AuthResponse entregarSesion(AuthResponse sesion, HttpServletRequest http, HttpServletResponse respuesta) {
        if (!CookieSesion.esClienteWeb(http) || sesion.getToken() == null) {
            return sesion;
        }
        cookieSesion.escribir(respuesta, sesion.getToken());
        return AuthResponse.builder()
                .id(sesion.getId())
                .email(sesion.getEmail())
                .rol(sesion.getRol())
                .debeCambiarPassword(sesion.getDebeCambiarPassword())
                .build();
    }

    private void contarFallo(String clave, Regla regla) {
        try {
            limitador.registrar(clave, regla);
        } catch (DemasiadosIntentosException ignorada) {
            // Ya estaba al límite: el próximo intento recibirá el 429.
        }
    }
}
