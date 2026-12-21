package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.EnlaceAcceso;
import java.security.SecureRandom;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.RegistroGimnasioRequest;
import ni.edu.uam.GimnasioAPI.dto.RegistroGimnasioResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.ConfiguracionAppRepository;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.RolRepository;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RegistroGimnasioService {

    private final GimnasioRepository gimnasioRepository;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final SucursalRepository sucursalRepository;
    private final PersonalRepository personalRepository;
    private final ConfiguracionAppRepository configuracionAppRepository;
    private final TenantLookupService tenantLookupService;
    private final PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper;
    private final AvisoCredenciales avisoCredenciales;
    private final PasswordResetService passwordResetService;

    /** Lo que quedó creado, para armar la respuesta. */
    private record Alta(Gimnasio gimnasio, Usuario administrador, Personal ficha, Sucursal sucursal) {}

    /** Con la contraseña que eligió quien registra. Solo la usa /api/gimnasios/registro, que desaparece. */
    @Transactional
    public RegistroGimnasioResponse registrar(RegistroGimnasioRequest request) {
        String password = ValidacionCuenta.password(request.administrador().password());
        // La contraseña la eligió el superadministrador: el dueño la cambia en su primer inicio.
        Alta alta = crear(request, password, true);
        avisoCredenciales.enviarAlConfirmar(alta.gimnasio().getId(), alta.administrador().getEmail(),
                alta.ficha().getNombres(), alta.administrador().getRol().getNombre(), password);
        return respuesta(alta, null);
    }

    /**
     * El administrador nace con una contraseña que nadie conoce y elige la suya con el enlace. Si el
     * enlace no se puede generar, no se crea nada: quedaría un gimnasio al que nadie puede entrar.
     */
    @Transactional
    public RegistroGimnasioResponse registrarConEnlace(RegistroGimnasioRequest request, Usuario autor) {
        byte[] azar = new byte[32];
        new SecureRandom().nextBytes(azar);
        Alta alta = crear(request, Base64.getEncoder().encodeToString(azar), false);
        return respuesta(alta, passwordResetService.emitirEnlaceAcceso(alta.administrador().getId(), autor));
    }

    private static RegistroGimnasioResponse respuesta(Alta alta, EnlaceAcceso enlace) {
        return new RegistroGimnasioResponse(
                alta.gimnasio().getId(),
                alta.gimnasio().getNombreComercial(),
                alta.gimnasio().getSlug(),
                alta.administrador().getEmail(),
                alta.administrador().getId(),
                alta.sucursal().getId(),
                enlace == null ? null : enlace.enlace(),
                enlace == null ? null : enlace.vence()
        );
    }

    private Alta crear(RegistroGimnasioRequest request, String password, boolean debeCambiarla) {
        UUID gimnasioId = TenantContext.requireTenantId();
        String nombreComercial = ValidacionCuenta.requerido(request.nombreComercial(), "nombre comercial");
        String correo = ValidacionCuenta.email(request.correo());
        String slug = ValidacionCuenta.requerido(request.slug(), "slug").toLowerCase(java.util.Locale.ROOT);
        String correoAdministrador = ValidacionCuenta.email(request.administrador().correo());

        if (gimnasioRepository.existsByNombreComercialIgnoreCase(nombreComercial)) {
            throw new ConflictoException("Ya existe un gimnasio con ese nombre comercial.");
        }
        if (gimnasioRepository.existsBySlugIgnoreCase(slug)) {
            throw new ConflictoException("Ese slug ya está registrado.");
        }
        if (tenantLookupService.correoUsuarioEnUso(correoAdministrador)) {
            throw new ConflictoException("El correo del administrador ya está en uso.");
        }

        Gimnasio gimnasio = new Gimnasio();
        gimnasio.setId(gimnasioId);
        gimnasio.setNombreComercial(nombreComercial);
        gimnasio.setCorreo(correo);
        gimnasio.setTelefono(request.telefono());
        gimnasio.setSlug(slug);
        gimnasio.setFechaAlta(LocalDateTime.now());
        gimnasio.setActivo(true);
        gimnasioRepository.save(gimnasio);

        Sucursal sucursal = sucursalRepository.save(crearSucursal(request.sucursalPrincipal()));

        Rol rolAdministrador = rolRepository.findByNombre("ROLE_ADMIN")
                .orElseThrow(() -> new IllegalStateException("El rol ROLE_ADMIN no está configurado."));
        Usuario administrador = new Usuario();
        administrador.setEmail(correoAdministrador);
        administrador.setPasswordHash(passwordEncoder.encode(password));
        administrador.setRol(rolAdministrador);
        administrador.setActivo(true);
        administrador.setGimnasioId(gimnasioId);
        administrador.setDebeCambiarPassword(debeCambiarla);
        administrador = usuarioRepository.save(administrador);

        Personal personal = new Personal();
        personal.setUsuario(administrador);
        personal.setNombres(ValidacionCuenta.requerido(request.administrador().nombres(), "nombres"));
        personal.setApellidos(ValidacionCuenta.requerido(request.administrador().apellidos(), "apellidos"));
        personal.setTelefono(request.administrador().telefono());
        personal.setSucursal(sucursal);
        personalRepository.save(personal);

        crearConfiguracionInicial(gimnasio);

        return new Alta(gimnasio, administrador, personal, sucursal);
    }

    private Sucursal crearSucursal(RegistroGimnasioRequest.SucursalPrincipal request) {
        Sucursal sucursal = new Sucursal();
        sucursal.setNombre(ValidacionCuenta.requerido(request.nombre(), "sucursal principal"));
        sucursal.setUbicacion(ValidacionCuenta.requerido(request.ubicacion(), "ubicación"));
        sucursal.setTelefono(request.telefono());
        sucursal.setCapacidad(request.capacidad());
        String[] horario = ni.edu.uam.GimnasioAPI.util.HorarioSucursal.horario(request.horarioApertura(), request.horarioCierre());
        sucursal.setHorarioApertura(horario[0]);
        sucursal.setHorarioCierre(horario[1]);
        sucursal.setDiasAtencion(ni.edu.uam.GimnasioAPI.util.HorarioSucursal.dias(request.diasAtencion()));
        sucursal.setPrincipal(true);
        return sucursal;
    }

    private void crearConfiguracionInicial(Gimnasio gimnasio) {
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("gymName", gimnasio.getNombreComercial());
        defaults.put("email", gimnasio.getCorreo());
        if (gimnasio.getTelefono() != null) {
            defaults.put("phone", gimnasio.getTelefono());
        }
        defaults.put("currency", "USD");
        defaults.put("taxRate", "0");
        defaults.put("theme", "system");
        defaults.put("themeSource", "system");
        defaults.put("accentColor", "#e50914");
        defaults.put("accentHoverColor", "#b91c1c");
        defaults.put("accentSoftColor", "#450a0a");

        String json;
        try {
            json = objectMapper.writeValueAsString(defaults);
        } catch (Exception e) {
            throw new IllegalStateException("No se pudo crear la configuración inicial del gimnasio.", e);
        }
        // Con el gimnasio explícito: save() con id = 1 hacía merge y podía dar con la fila de otro.
        configuracionAppRepository.guardarDelGimnasio(gimnasio.getId(), 1, json);
    }
}
