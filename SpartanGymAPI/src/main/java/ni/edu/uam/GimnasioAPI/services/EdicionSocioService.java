package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ActualizarSocioRequest;
import ni.edu.uam.GimnasioAPI.dto.ContactoSocioRequest;
import ni.edu.uam.GimnasioAPI.dto.SocioCambioResponse;
import ni.edu.uam.GimnasioAPI.dto.SocioResponse;
import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import ni.edu.uam.GimnasioAPI.exceptions.CedulaDuplicadaException;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import ni.edu.uam.GimnasioAPI.repositories.ConversacionRepository;
import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.dto.CambiarSucursalSocioRequest;
import ni.edu.uam.GimnasioAPI.models.SocioCambio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.SocioCambioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * HU-08: recepción y administración corrigen los datos de un socio ya registrado.
 * El correo sigue siendo único (en toda la plataforma, porque es el usuario de inicio de sesión)
 * y la cédula, única dentro del gimnasio. Cada edición deja constancia de quién y cuándo.
 * HU-37: el socio usa las mismas reglas para cambiar su propio contacto desde la app.
 */
@Service
@RequiredArgsConstructor
public class EdicionSocioService {

    static final int MAXIMO_NOMBRE = 100;
    static final int MAXIMO_DIRECCION = 200;

    private final SocioRepository socioRepository;
    private final UsuarioRepository usuarioRepository;
    private final SocioCambioRepository cambioRepository;
    private final TenantLookupService tenantLookupService;
    private final SocioService socioService;
    private final SucursalRepository sucursalRepository;
    private final ConversacionRepository conversacionRepository;

    @Transactional
    public SocioResponse actualizar(UUID socioId, ActualizarSocioRequest request, Authentication auth) {
        if (request == null) {
            throw new ReglaNegocioException("Faltan los datos del socio.");
        }
        Socio socio = socioRepository.findById(socioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));

        return guardar(socio,
                nombre(request.nombres(), "nombres"),
                nombre(request.apellidos(), "apellidos"),
                ValidacionCuenta.email(request.email()),
                ValidacionCuenta.telefono(request.telefono()),
                ValidacionCuenta.opcional(request.direccion(), "dirección", MAXIMO_DIRECCION),
                ValidacionCuenta.cedula(request.cedula()),
                auth);
    }

    /**
     * HU-37: el socio autenticado cambia su correo, teléfono o dirección. Nombre y cédula quedan
     * como están (los corrige recepción), sin volver a validarlos: una cédula antigua con otro
     * formato no debe impedirle actualizar su teléfono.
     */
    @Transactional
    public SocioResponse actualizarContactoPropio(ContactoSocioRequest request, Authentication auth) {
        if (request == null) {
            throw new ReglaNegocioException("Faltan los datos de contacto.");
        }
        if (auth == null || auth.getName() == null) {
            throw new AccesoDenegadoException("Sesión no válida");
        }
        Usuario cuenta = usuarioRepository.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new AccesoDenegadoException("Sesión no válida"));
        Socio socio = socioRepository.findById(cuenta.getId())
                .orElseThrow(() -> new AccesoDenegadoException("Solo un socio puede cambiar sus datos de contacto aquí."));

        return guardar(socio,
                socio.getNombres(),
                socio.getApellidos(),
                ValidacionCuenta.email(request.email()),
                ValidacionCuenta.telefono(request.telefono()),
                ValidacionCuenta.opcional(request.direccion(), "dirección", MAXIMO_DIRECCION),
                vacioANull(socio.getCedula()),
                auth);
    }

    private SocioResponse guardar(Socio socio, String nombres, String apellidos, String email,
                                  String telefono, String direccion, String cedula, Authentication auth) {
        UUID socioId = socio.getUsuarioId();
        Usuario cuenta = socio.getUsuario();

        List<String> campos = new ArrayList<>();
        if (!Objects.equals(nombres, socio.getNombres())) campos.add("nombres");
        if (!Objects.equals(apellidos, socio.getApellidos())) campos.add("apellidos");
        boolean cambiaCorreo = !email.equalsIgnoreCase(cuenta.getEmail());
        if (cambiaCorreo) campos.add("correo");
        if (!Objects.equals(telefono, vacioANull(socio.getTelefono()))) campos.add("teléfono");
        if (!Objects.equals(direccion, vacioANull(socio.getDireccion()))) campos.add("dirección");
        boolean cambiaCedula = !Objects.equals(cedula, vacioANull(socio.getCedula()));
        if (cambiaCedula) campos.add("cédula");

        if (campos.isEmpty()) {
            return socioService.detalle(socioId);
        }

        if (cambiaCorreo && tenantLookupService.correoUsuarioEnUso(email)) {
            throw new ConflictoException("Ese correo ya lo usa otra cuenta.");
        }
        if (cambiaCedula && cedula != null && socioRepository.existsByCedula(cedula)) {
            throw new CedulaDuplicadaException();
        }

        // Quién hace el cambio se anota antes de tocar el correo: si es el propio socio, después ya
        // no se encontraría por el correo con el que inició sesión (y su entidad tendría el nuevo).
        Usuario actor = auth == null || auth.getName() == null ? null
                : usuarioRepository.findByEmailIgnoreCase(auth.getName()).orElse(null);
        UUID actorId = actor != null ? actor.getId() : null;
        String actorEmail = actor != null ? actor.getEmail()
                : auth != null && auth.getName() != null ? auth.getName() : "desconocido";

        socio.setNombres(nombres);
        socio.setApellidos(apellidos);
        socio.setTelefono(telefono);
        socio.setDireccion(direccion);
        socio.setCedula(cedula);
        if (cambiaCorreo) {
            cuenta.setEmail(email);
            // El JWT identifica al socio por su correo: las sesiones con el correo viejo se cierran
            // y vuelve a entrar con el nuevo.
            cuenta.cerrarSesionesAbiertas();
            usuarioRepository.save(cuenta);
        }
        socioRepository.save(socio);

        SocioCambio cambio = new SocioCambio();
        cambio.setSocioId(socioId);
        cambio.setActorId(actorId);
        cambio.setActorEmail(actorEmail);
        cambio.setCampos(String.join(", ", campos));
        cambioRepository.save(cambio);

        return socioService.detalle(socioId);
    }

    /**
     * Administración asigna o cambia la sucursal. Pagos, asistencias, rutinas y membresía no se
     * tocan. Un entrenador de otra sede no puede seguir asignado: se quita solo con confirmación.
     */
    @Transactional
    public SocioResponse cambiarSucursal(UUID socioId, CambiarSucursalSocioRequest request, Authentication auth) {
        if (request == null || request.sucursalId() == null) {
            throw new ReglaNegocioException("Elige la sucursal del socio.");
        }
        Socio socio = socioRepository.findById(socioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
        Sucursal destino = sucursalRepository.findById(request.sucursalId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada"));
        if (socio.getSucursal() != null && socio.getSucursal().getId().equals(destino.getId())) {
            return socioService.detalle(socioId);
        }

        Personal entrenador = socio.entrenadorVigente();
        if (entrenador != null && entrenador.getSucursal() != null
                && !entrenador.getSucursal().getId().equals(destino.getId())) {
            if (!request.quitarEntrenador()) {
                throw new ConflictoException(entrenador.getNombres() + " " + entrenador.getApellidos()
                        + " es entrenador de otra sucursal. Al cambiarla, el socio queda sin entrenador "
                        + "y su chat pasa a solo lectura. Confirma para continuar.");
            }
            conversacionRepository.findBySocio_UsuarioIdAndActivaTrue(socioId).ifPresent(c -> {
                c.setActiva(false);
                conversacionRepository.save(c);
            });
            socio.setEntrenadorAsignado(null);
        }

        socio.setSucursal(destino);
        socioRepository.save(socio);
        anotar(socioId, List.of("sucursal"), auth == null || auth.getName() == null ? null
                : usuarioRepository.findByEmailIgnoreCase(auth.getName()).orElse(null), auth);
        return socioService.detalle(socioId);
    }

    private void anotar(UUID socioId, List<String> campos, Usuario actor, Authentication auth) {
        SocioCambio cambio = new SocioCambio();
        cambio.setSocioId(socioId);
        cambio.setActorId(actor != null ? actor.getId() : null);
        cambio.setActorEmail(actor != null ? actor.getEmail()
                : auth != null && auth.getName() != null ? auth.getName() : "desconocido");
        cambio.setCampos(String.join(", ", campos));
        cambioRepository.save(cambio);
    }

    @Transactional(readOnly = true)
    public List<SocioCambioResponse> historial(UUID socioId) {
        if (!socioRepository.existsById(socioId)) {
            throw new RecursoNoEncontradoException("Socio no encontrado");
        }
        return cambioRepository.findTop20BySocioIdOrderByFechaDesc(socioId).stream()
                .map(SocioCambioResponse::de)
                .toList();
    }

    private static String nombre(String valor, String campo) {
        String normalizado = ValidacionCuenta.requerido(valor, campo);
        if (normalizado.length() > MAXIMO_NOMBRE) {
            throw new ReglaNegocioException("El campo " + campo + " admite hasta " + MAXIMO_NOMBRE + " caracteres.");
        }
        return normalizado;
    }

    private static String vacioANull(String valor) {
        return valor == null || valor.isBlank() ? null : valor;
    }
}
