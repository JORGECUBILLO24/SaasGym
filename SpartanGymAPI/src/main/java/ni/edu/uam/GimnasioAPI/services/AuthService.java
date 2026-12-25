package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.AuthResponse;
import ni.edu.uam.GimnasioAPI.dto.LoginRequest;
import ni.edu.uam.GimnasioAPI.dto.RegisterRequest;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.RolRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.JwtService;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Set<String> ROLES_QUE_REGISTRAN = Set.of("ROLE_ADMIN", "ROLE_RECEPCIONISTA", "ROLE_SUPERADMIN");

    private final UsuarioRepository usuarioRepository;
    private final SocioRepository socioRepository;
    private final SucursalRepository sucursalRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    private final NotificacionService notificacionService;
    private final TenantLookupService tenantLookupService;
    private final PersonalRepository personalRepository;
    private final VerificacionCorreoService verificacionCorreo;
    private final LimitesPlanService limitesPlan;
    private final SegundoFactorService segundoFactor;

    /**
     * APP_VERIFICAR_CORREO: con false las cuentas que la gente crea por su cuenta nacen
     * verificadas, sin código ni envío. Es para cuando todavía no hay proveedor de correo.
     */
    @org.springframework.beans.factory.annotation.Value("${app.auth.verificar-correo:true}")
    private boolean exigirVerificacionDeCorreo = true;

    /** Solo para pruebas: enciende o apaga la verificación sin levantar Spring. */
    void exigirVerificacionDeCorreo(boolean exigir) {
        this.exigirVerificacionDeCorreo = exigir;
    }

    /** Registro hecho por el personal (recepción o administración): la cuenta queda lista. */
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        return register(request, false);
    }

    private static boolean registraElPersonal() {
        Authentication sesion = SecurityContextHolder.getContext().getAuthentication();
        return sesion != null && sesion.getAuthorities().stream().anyMatch(permiso ->
                ROLES_QUE_REGISTRAN.contains(permiso.getAuthority()));
    }

    /**
     * @param autoRegistro la persona crea su propia cuenta: el correo queda sin verificar, se le
     *                     envía un código de 6 dígitos y no recibe sesión hasta confirmarlo.
     *                     Con APP_VERIFICAR_CORREO=false la cuenta nace verificada y no se envía
     *                     ningún correo (ni el código ni la bienvenida); entra desde el login.
     */
    @Transactional
    public AuthResponse register(RegisterRequest request, boolean autoRegistro) {
        String email = ValidacionCuenta.email(request.getEmail());
        String password = ValidacionCuenta.password(request.getPassword());
        String nombres = ValidacionCuenta.requerido(request.getNombres(), "nombres");
        String apellidos = ValidacionCuenta.requerido(request.getApellidos(), "apellidos");
        String cedula = ValidacionCuenta.cedula(request.getCedula());
        if (cedula != null && socioRepository.existsByCedula(cedula)) {
            throw new CedulaDuplicadaException();
        }
        if (tenantLookupService.correoUsuarioEnUso(email)) {
            // Al personal se le puede decir que el correo ya está; a quien crea su cuenta, no.
            if (!autoRegistro && registraElPersonal()) {
                throw new ConflictoException("Ese correo ya está en uso. Si el socio ya está registrado, búscalo en Socios; si no, usa otro correo.");
            }
            throw new ConflictoException("No pudimos crear la cuenta con esos datos. Si ya tienes una cuenta, inicia sesión o recupera tu contraseña.");
        }

        Rol rolSocio = rolRepository.findByNombre("ROLE_SOCIO")
                .orElseThrow(() -> new IllegalStateException("Error: Rol ROLE_SOCIO no encontrado en BD."));

        limitesPlan.exigirLugarParaSocio(autoRegistro);

        Usuario usuario = new Usuario();
        usuario.setEmail(email);
        usuario.setPasswordHash(passwordEncoder.encode(password));
        usuario.setRol(rolSocio);
        usuario.setActivo(true);
        boolean pideCodigo = autoRegistro && exigirVerificacionDeCorreo;
        usuario.setCorreoVerificado(!pideCodigo);
        // Si la creó el personal, la contraseña la conoce otra persona: se cambia al entrar.
        usuario.setDebeCambiarPassword(!autoRegistro);
        // Hibernate asigna @TenantId recién en el INSERT; sin esto el JWT y el correo de
        // bienvenida veían el usuario sin gimnasio.
        usuario.setGimnasioId(TenantContext.requireTenantId());

        usuario = usuarioRepository.save(usuario);

        Socio socio = new Socio();
        socio.setUsuario(usuario);
        socio.setNombres(nombres);
        socio.setApellidos(apellidos);
        socio.setTelefono(request.getTelefono());
        socio.setCedula(cedula);
        socio.setEstadoAcceso("Inactivo");
        if (request.getSucursalId() != null) {
            Sucursal sucursal = sucursalRepository.findById(request.getSucursalId())
                    .orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada"));
            socio.setSucursal(sucursal);
        }

        socioRepository.save(socio);

        if (autoRegistro) {
            // Sin sesión todavía. Con la verificación activa primero confirma su correo con el
            // código (la bienvenida se envía al verificar); apagada, la cuenta ya quedó lista.
            if (pideCodigo) {
                verificacionCorreo.enviarCodigo(usuario);
            }
            return AuthResponse.builder()
                    .id(usuario.getId().toString())
                    .email(usuario.getEmail())
                    .rol(rolSocio.getNombre())
                    .verificacionPendiente(pideCodigo)
                    .build();
        }

        // Generamos el Token JWT
        UserDetailsImpl userDetails = new UserDetailsImpl(usuario);
        String token = jwtService.generateToken(userDetails);

        // Enviamos el correo en segundo plano
        notificacionService.enviarCorreoBienvenida(usuario.getGimnasioId(), usuario.getEmail(), nombres);

        // Hacemos el ÚNICO return correcto al final
        return AuthResponse.builder()
                .id(usuario.getId().toString())
                .token(token)
                .email(usuario.getEmail())
                .rol(rolSocio.getNombre())
                .build();
    }

    public AuthResponse login(LoginRequest request) {
        String email = ValidacionCuenta.email(request.getEmail());
        if (!ValidacionCuenta.passwordProcesable(request.getPassword())) {
            // BCrypt no procesa más de 72 bytes: nunca puede coincidir. Cuenta como intento fallido.
            throw new org.springframework.security.authentication.BadCredentialsException("Contraseña fuera de rango");
        }
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, request.getPassword())
        );

        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new IllegalStateException("Usuario no encontrado tras autenticación."));
        // Solo después de comprobar la contraseña: así no revela qué correos están pendientes.
        if (!Boolean.TRUE.equals(usuario.getCorreoVerificado())) {
            // Con el gimnasio suspendido no se le manda un código que no podría usar.
            exigirGimnasioConServicio(usuario);
            // Le llega un código vigente (respeta la espera de 60 s entre envíos).
            verificacionCorreo.reenviar(email);
            throw new CorreoNoVerificadoException();
        }
        if (Gimnasio.PLATAFORMA_ID.equals(usuario.getGimnasioId())) {
            segundoFactor.exigir(usuario.getId(), request.getCodigo());
        }

        return iniciarSesion(usuario);
    }

    /** Confirma el correo con el código y abre la sesión, como un inicio de sesión normal. */
    @Transactional(noRollbackFor = ReglaNegocioException.class)
    public AuthResponse verificarCorreo(String email, String codigo) {
        return iniciarSesion(verificacionCorreo.verificar(email, codigo));
    }

    public void reenviarCodigo(String email) {
        verificacionCorreo.reenviar(email);
    }

    /**
     * Por aquí pasan todas las formas de entrar: contraseña, Google, código del correo y cambio de contraseña.
     * Por eso se niega aquí si el gimnasio está suspendido por pago, cuando ya se sabe quién entra.
     */
    AuthResponse iniciarSesion(Usuario usuario) {
        exigirGimnasioConServicio(usuario);
        UserDetailsImpl userDetails = new UserDetailsImpl(usuario);
        String token = jwtService.generateToken(userDetails, sucursalDe(usuario.getId()));

        return AuthResponse.builder()
                .id(usuario.getId().toString())
                .token(token)
                .email(usuario.getEmail())
                .rol(usuario.nombreRol())
                .debeCambiarPassword(Boolean.TRUE.equals(usuario.getDebeCambiarPassword()))
                .build();
    }

    private void exigirGimnasioConServicio(Usuario usuario) {
        if (tenantLookupService.suspendidoPorPago(usuario.getGimnasioId())) {
            throw new GimnasioSuspendidoException("ROLE_ADMIN".equals(usuario.nombreRol()));
        }
    }

    private java.util.UUID sucursalDe(java.util.UUID usuarioId) {
        return personalRepository.findById(usuarioId)
                .map(personal -> personal.getSucursal())
                .or(() -> socioRepository.findById(usuarioId).map(Socio::getSucursal))
                .map(Sucursal::getId)
                .orElse(null);
    }

    /**
     * El usuario cambia su propia contraseña (obligatorio si era temporal). Pide la actual,
     * cierra las demás sesiones y devuelve una sesión nueva con la clave ya definitiva.
     */
    @Transactional
    public AuthResponse cambiarPasswordPropia(String email, String passwordActual, String passwordNueva) {
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new NoAutenticadoException("Inicia sesión de nuevo."));
        if (!ValidacionCuenta.passwordProcesable(passwordActual)
                || !passwordEncoder.matches(passwordActual, usuario.getPasswordHash())) {
            throw new ReglaNegocioException("La contraseña actual no es correcta.");
        }
        String nueva = ValidacionCuenta.password(passwordNueva);
        if (passwordEncoder.matches(nueva, usuario.getPasswordHash())) {
            throw new ReglaNegocioException("La nueva contraseña debe ser distinta de la actual.");
        }
        usuario.setPasswordHash(passwordEncoder.encode(nueva));
        usuario.setDebeCambiarPassword(false);
        usuario.cerrarSesionesAbiertas();
        return iniciarSesion(usuarioRepository.save(usuario));
    }
}
