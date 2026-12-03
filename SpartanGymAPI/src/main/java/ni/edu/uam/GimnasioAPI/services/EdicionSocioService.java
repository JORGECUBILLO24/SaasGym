package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ActualizarSocioRequest;
import ni.edu.uam.GimnasioAPI.dto.SocioCambioResponse;
import ni.edu.uam.GimnasioAPI.dto.SocioResponse;
import ni.edu.uam.GimnasioAPI.exceptions.CedulaDuplicadaException;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Socio;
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

    @Transactional
    public SocioResponse actualizar(UUID socioId, ActualizarSocioRequest request, Authentication auth) {
        if (request == null) {
            throw new ReglaNegocioException("Faltan los datos del socio.");
        }
        Socio socio = socioRepository.findById(socioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
        Usuario cuenta = socio.getUsuario();

        String nombres = nombre(request.nombres(), "nombres");
        String apellidos = nombre(request.apellidos(), "apellidos");
        String email = ValidacionCuenta.email(request.email());
        String telefono = ValidacionCuenta.telefono(request.telefono());
        String direccion = ValidacionCuenta.opcional(request.direccion(), "dirección", MAXIMO_DIRECCION);
        String cedula = ValidacionCuenta.cedula(request.cedula());

        List<String> campos = new ArrayList<>();
        if (!nombres.equals(socio.getNombres())) campos.add("nombres");
        if (!apellidos.equals(socio.getApellidos())) campos.add("apellidos");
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

        Usuario actor = auth == null || auth.getName() == null ? null
                : usuarioRepository.findByEmailIgnoreCase(auth.getName()).orElse(null);
        SocioCambio cambio = new SocioCambio();
        cambio.setSocioId(socioId);
        cambio.setActorId(actor != null ? actor.getId() : null);
        cambio.setActorEmail(actor != null ? actor.getEmail()
                : auth != null && auth.getName() != null ? auth.getName() : "desconocido");
        cambio.setCampos(String.join(", ", campos));
        cambioRepository.save(cambio);

        return socioService.detalle(socioId);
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
