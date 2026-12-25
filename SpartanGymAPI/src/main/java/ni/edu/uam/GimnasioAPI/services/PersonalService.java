package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ActualizarPerfilRequest;
import ni.edu.uam.GimnasioAPI.dto.AuthResponse;
import ni.edu.uam.GimnasioAPI.dto.PersonalResponse;
import ni.edu.uam.GimnasioAPI.dto.RegisterPersonalRequest;
import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.security.CambiosDePeticion;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.RolRepository;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FotoPerfilValidator;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class PersonalService {

    private static final String ROL_ADMIN = "ROLE_ADMIN";
    private static final Set<String> ROLES_PERSONAL = Set.of(
            ROL_ADMIN,
            "ROLE_RECEPCIONISTA",
            "ROLE_ENTRENADOR"
    );

    private final LimitesPlanService limitesPlan;
    private final UsuarioRepository usuarioRepository;
    private final PersonalRepository personalRepository;
    private final SucursalRepository sucursalRepository;
    private final RolRepository rolRepository;
    private final GimnasioRepository gimnasioRepository;
    private final PasswordEncoder passwordEncoder;
    private final TenantLookupService tenantLookupService;
    private final AvisoCredenciales avisoCredenciales;
    private final PuestoService puestoService;

    @Transactional(readOnly = true)
    public List<PersonalResponse> listarPersonal() {
        var puestos = puestoService.nombres();
        return personalRepository.findAll().stream()
                .map(personal -> toResponse(personal, puestos))
                .toList();
    }

    /** Da el rol completo: si tenía un puesto que lo limitaba, lo pierde. */
    @Transactional
    public PersonalResponse actualizarRol(UUID usuarioId, String rol) {
        return darRol(usuarioId, normalizarRol(rol), null);
    }

    /** Da un puesto y el rol del que parte. */
    @Transactional
    public PersonalResponse asignarPuesto(UUID usuarioId, UUID puestoId) {
        if (puestoId == null) {
            throw new ReglaNegocioException("Elige el puesto.");
        }
        return darRol(usuarioId, puestoService.exigir(puestoId).rol(), puestoId);
    }

    private PersonalResponse darRol(UUID usuarioId, String rolSolicitado, UUID puestoId) {
        Rol nuevoRol = rolRepository.findByNombre(rolSolicitado)
                .orElseThrow(() -> new IllegalStateException("Rol " + rolSolicitado + " no configurado"));

        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
        protegerSuperadmin(usuario);
        if (!ROL_ADMIN.equals(rolSolicitado) || puestoId != null) {
            protegerUltimoAdministrador(usuario);
        }

        // El JWT lleva el rol: al cambiarlo se cierran sus sesiones para que el próximo token sea el correcto.
        // El puesto no va en el token, así que cambiar solo eso no saca a nadie.
        if (!rolSolicitado.equals(usuario.getRol().getNombre())) {
            usuario.setRol(nuevoRol);
            usuario.cerrarSesionesAbiertas();
            usuarioRepository.save(usuario);
        }

        Personal personal = personalRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Personal no encontrado"));
        var puestos = puestoService.nombres();
        CambiosDePeticion.anotar("Puesto", puestos.get(personal.getPuestoId()), puestos.get(puestoId));
        personal.setPuestoId(puestoId);

        return toResponse(personalRepository.save(personal));
    }

    @Transactional
    public PersonalResponse actualizarSucursal(UUID usuarioId, UUID sucursalId) {
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
        protegerSuperadmin(usuario);
        Personal personal = personalRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Personal no encontrado"));

        personal.setSucursal(obtenerSucursalOpcional(sucursalId));
        // El JWT lleva la sucursal: igual que con el rol, el próximo inicio trae la nueva.
        usuario.cerrarSesionesAbiertas();
        usuarioRepository.save(usuario);
        return toResponse(personalRepository.save(personal));
    }

    @Transactional
    public PersonalResponse desactivarPersonal(UUID usuarioId) {
        Usuario usuario = usuarioRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));

        Personal personal = personalRepository.findById(usuarioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Personal no encontrado"));
        protegerSuperadmin(usuario);
        protegerUltimoAdministrador(usuario);

        usuario.setActivo(false);
        usuarioRepository.save(usuario);

        return toResponse(personal);
    }

    @Transactional
    public AuthResponse registrarPersonal(RegisterPersonalRequest request) {
        String email = ValidacionCuenta.email(request.getEmail());
        String password = ValidacionCuenta.password(request.getPassword());
        String nombres = ValidacionCuenta.requerido(request.getNombres(), "nombres");
        String apellidos = ValidacionCuenta.requerido(request.getApellidos(), "apellidos");
        String fotoUrl = FotoPerfilValidator.validar(request.getFotoUrl());
        if (tenantLookupService.correoUsuarioEnUso(email)) {
            throw new ConflictoException("El correo ya está en uso.");
        }

        String rolSolicitado = normalizarRol(request.getRol());
        Rol rol = rolRepository.findByNombre(rolSolicitado)
                .orElseThrow(() -> new IllegalStateException("Rol " + rolSolicitado + " no configurado"));

        limitesPlan.exigirLugarParaPersonal();

        Usuario usuario = new Usuario();
        usuario.setEmail(email);
        usuario.setPasswordHash(passwordEncoder.encode(password));
        usuario.setRol(rol);
        usuario.setActivo(true);
        usuario.setFotoUrl(fotoUrl);
        // Hibernate asigna @TenantId recién en el INSERT; se fija ya para que el objeto
        // en memoria tenga su gimnasio desde el primer momento.
        usuario.setGimnasioId(TenantContext.requireTenantId());
        // La contraseña la eligió administración: el empleado debe cambiarla al primer inicio.
        usuario.setDebeCambiarPassword(true);
        usuario = usuarioRepository.save(usuario);

        Personal personal = new Personal();
        personal.setUsuario(usuario);
        personal.setNombres(nombres);
        personal.setApellidos(apellidos);
        personal.setTelefono(request.getTelefono());
        personal.setEspecialidad(request.getEspecialidad());
        personal.setSucursal(obtenerSucursalOpcional(request.getSucursalId()));

        personalRepository.save(personal);

        // HU-03: el empleado recibe por correo su usuario y la contraseña temporal.
        avisoCredenciales.enviarAlConfirmar(usuario.getGimnasioId(), usuario.getEmail(),
                nombres, rol.getNombre(), password);

        // Sin token: quien registra es el administrador, no debe recibir una sesión del empleado.
        return AuthResponse.builder()
                .id(usuario.getId().toString())
                .email(usuario.getEmail())
                .rol(rol.getNombre())
                .build();
    }

    @Transactional
    public PersonalResponse actualizarPerfilActual(Authentication auth, ActualizarPerfilRequest request) {
        if (auth == null || auth.getName() == null) {
            throw new NoAutenticadoException("Usuario no autenticado");
        }

        Usuario usuario = usuarioRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new NoAutenticadoException("Usuario no encontrado"));
        Personal personal = personalRepository.findById(usuario.getId())
                .orElseThrow(() -> new AccesoDenegadoException("Perfil de personal no encontrado"));

        if (request.getEmail() != null && !request.getEmail().isBlank()) {
            String nuevoCorreo = ValidacionCuenta.email(request.getEmail());
            if (!nuevoCorreo.equalsIgnoreCase(usuario.getEmail())) {
                // El correo es el usuario de inicio de sesión en toda la plataforma.
                if (tenantLookupService.correoUsuarioEnUso(nuevoCorreo)) {
                    throw new ConflictoException("Ese correo ya lo usa otra cuenta.");
                }
                usuario.setEmail(nuevoCorreo);
                // El JWT identifica a la persona por su correo: se cierran las sesiones del correo viejo.
                usuario.cerrarSesionesAbiertas();
            }
        }
        if (request.getNombres() != null && !request.getNombres().isBlank()) {
            personal.setNombres(request.getNombres().trim());
        }
        if (request.getApellidos() != null && !request.getApellidos().isBlank()) {
            personal.setApellidos(request.getApellidos().trim());
        }
        if (request.getTelefono() != null) {
            personal.setTelefono(request.getTelefono().trim());
        }
        if (request.getEspecialidad() != null) {
            personal.setEspecialidad(request.getEspecialidad().trim());
        }
        // Recepción y entrenadores no eligen su propia sucursal: es lo que limita qué socios,
        // pedidos e inventario pueden tocar. Si la mandan se ignora; la asigna administración.
        String rolActual = usuario.getRol() != null ? usuario.getRol().getNombre() : "";
        if (request.getSucursalId() != null && !AlcanceSucursal.esRolDeSucursal(rolActual)) {
            personal.setSucursal(obtenerSucursalOpcional(request.getSucursalId()));
        }

        usuarioRepository.save(usuario);
        return toResponse(personalRepository.save(personal));
    }

    /**
     * Sin un administrador activo nadie podría gestionar el gimnasio. Se bloquea la fila del
     * gimnasio antes de contar: si dos administradores se quitan entre sí a la vez, la segunda
     * petición espera a la primera y ya no encuentra a nadie más.
     */
    private void protegerUltimoAdministrador(Usuario usuario) {
        boolean esAdminActivo = Boolean.TRUE.equals(usuario.getActivo())
                && usuario.getRol() != null && ROL_ADMIN.equals(usuario.getRol().getNombre());
        if (!esAdminActivo) {
            return;
        }
        gimnasioRepository.bloquearPorId(usuario.getGimnasioId());
        // Uno con puesto no cuenta: no puede nombrar a otro ni cambiar permisos.
        if (usuarioRepository.contarOtrosAdministradoresSinPuesto(usuario.getGimnasioId(), usuario.getId()) == 0
                && puestoService.permisosDe(usuario.getId()).isEmpty()) {
            throw new ConflictoException("Es el único administrador activo del gimnasio. Nombra a otro antes de quitarlo.");
        }
    }

    private void protegerSuperadmin(Usuario usuario) {
        if (usuario.getRol() != null && "ROLE_SUPERADMIN".equals(usuario.getRol().getNombre())) {
            throw new AccesoDenegadoException("La cuenta de superadministrador no se puede modificar desde aquí");
        }
    }

    private String normalizarRol(String rol) {
        String rolNormalizado = rol == null || rol.isBlank()
                ? "ROLE_ENTRENADOR"
                : rol.trim().toUpperCase();

        if (!rolNormalizado.startsWith("ROLE_")) {
            rolNormalizado = "ROLE_" + rolNormalizado;
        }

        if (!ROLES_PERSONAL.contains(rolNormalizado)) {
            throw new ReglaNegocioException("Rol de personal no permitido: " + rolNormalizado);
        }

        return rolNormalizado;
    }

    private Sucursal obtenerSucursalOpcional(UUID sucursalId) {
        if (sucursalId == null) {
            return null;
        }

        return sucursalRepository.findById(sucursalId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada"));
    }

    private PersonalResponse toResponse(Personal personal) {
        return toResponse(personal, personal.getPuestoId() == null ? java.util.Map.of() : puestoService.nombres());
    }

    private PersonalResponse toResponse(Personal personal, java.util.Map<UUID, String> puestos) {
        Usuario usuario = personal.getUsuario();

        return PersonalResponse.builder()
                .id(personal.getUsuarioId())
                .nombres(personal.getNombres())
                .apellidos(personal.getApellidos())
                .email(usuario.getEmail())
                .telefono(personal.getTelefono())
                .rol(usuario.nombreRol())
                .especialidad(personal.getEspecialidad())
                .sucursalId(personal.getSucursal() != null ? personal.getSucursal().getId() : null)
                .sucursal(personal.getSucursal() != null ? personal.getSucursal().getNombre() : null)
                .activo(usuario.getActivo())
                .puestoId(personal.getPuestoId())
                .puesto(personal.getPuestoId() == null ? null : puestos.get(personal.getPuestoId()))
                .build();
    }
}
