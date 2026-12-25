package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.util.EstadoAccesoSocio;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.EstadoSocioResponse;
import ni.edu.uam.GimnasioAPI.dto.SocioResponse;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class SocioService {

    private final SocioRepository socioRepository;
    private final MembresiaSocioRepository membresiaRepository;
    private final UsuarioRepository usuarioRepository;
    private final AlcanceSucursal alcanceSucursal;

    /**
     * Listado para el panel. Recepción y entrenadores solo ven los socios de su sucursal; el
     * admin, todos. El socio de otra sede igual puede entrar escaneando el QR de recepción.
     */
    @Transactional(readOnly = true)
    public List<SocioResponse> listarSocios(Authentication auth) {
        Usuario actor = auth == null || auth.getName() == null ? null
                : usuarioRepository.findByEmailIgnoreCase(auth.getName()).orElse(null);
        boolean esPersonalDeSucursal = actor != null && actor.getRol() != null
                && AlcanceSucursal.esRolDeSucursal(actor.getRol().getNombre());
        Optional<UUID> sucursal = esPersonalDeSucursal ? alcanceSucursal.sucursalRestringida(actor) : Optional.empty();
        List<Socio> socios = sucursal.map(socioRepository::findBySucursal_Id).orElseGet(socioRepository::findAll);
        // Una consulta para todos: preguntarlo socio por socio se vuelve lento con cientos.
        Map<UUID, MembresiaSocio> activas = membresiaRepository.findByEstado("Activa").stream()
                .collect(Collectors.toMap(membresia -> membresia.getSocio().getUsuarioId(), membresia -> membresia, (una, otra) -> una));
        Set<UUID> tuvieron = membresiaRepository.sociosQueTuvieron();
        return socios.stream()
                .map(socio -> mapearSocio(socio, Optional.ofNullable(activas.get(socio.getUsuarioId())), tuvieron.contains(socio.getUsuarioId())))
                .toList();
    }

    public EstadoSocioResponse consultarEstado(UUID socioId) {
        Socio socio = socioRepository.findById(socioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Error: Socio no encontrado"));

        EstadoSocioResponse response = new EstadoSocioResponse();
        response.setNombres(socio.getNombres());
        response.setApellidos(socio.getApellidos());
        response.setEstadoAcceso(socio.getEstadoAcceso());

        // Buscamos si tiene alguna membresía Activa
        Optional<MembresiaSocio> membresiaActiva = membresiaRepository.findBySocioUsuarioIdAndEstado(socioId, "Activa");

        if (membresiaActiva.isPresent()) {
            response.setTieneMembresiaActiva(true);
            response.setTipoMembresia(membresiaActiva.get().getTipoMembresia().getNombre());
            response.setFechaVencimiento(membresiaActiva.get().getFechaVencimiento());
        } else {
            response.setTieneMembresiaActiva(false);
            response.setTipoMembresia("Ninguna / Vencida");
            response.setFechaVencimiento(null);
        }

        return response;
    }

    /** Ficha de un socio con el mismo formato que el listado. */
    @Transactional(readOnly = true)
    public SocioResponse detalle(UUID socioId) {
        return socioRepository.findById(socioId)
                .map(this::mapearSocio)
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
    }

    private SocioResponse mapearSocio(Socio socio) {
        return mapearSocio(socio, membresiaRepository.findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa"),
                membresiaRepository.existsBySocioUsuarioId(socio.getUsuarioId()));
    }

    private static SocioResponse mapearSocio(Socio socio, Optional<MembresiaSocio> membresiaActiva, boolean tuvoMembresia) {
        Personal entrenador = socio.entrenadorVigente();

        return SocioResponse.builder()
                .id(socio.getUsuarioId())
                .nombres(socio.getNombres())
                .apellidos(socio.getApellidos())
                .email(socio.getUsuario().getEmail())
                .telefono(socio.getTelefono())
                .cedula(socio.getCedula())
                .direccion(socio.getDireccion())
                .sucursalId(socio.getSucursal() != null ? socio.getSucursal().getId() : null)
                .sucursal(socio.getSucursal() != null ? socio.getSucursal().getNombre() : null)
                .estadoAcceso(EstadoAccesoSocio.visible(socio.getEstadoAcceso(), membresiaActiva.orElse(null),
                        membresiaActiva.isPresent() || tuvoMembresia))
                .fotoUrl(socio.getUsuario().getFotoUrl())
                .tipoMembresia(membresiaActiva.map(m -> m.getTipoMembresia().getNombre()).orElse("Sin membresia"))
                .estadoMembresia(membresiaActiva.map(MembresiaSocio::getEstado).orElse("Inactiva"))
                .fechaVencimiento(membresiaActiva.map(MembresiaSocio::getFechaVencimiento).orElse(null))
                .tipoMembresiaSiguienteId(socio.getTipoMembresiaSiguiente() != null
                        ? socio.getTipoMembresiaSiguiente().getId() : null)
                .tipoMembresiaSiguiente(socio.getTipoMembresiaSiguiente() != null
                        ? socio.getTipoMembresiaSiguiente().getNombre() : null)
                .entrenadorAsignadoId(entrenador != null ? entrenador.getUsuarioId() : null)
                .entrenadorAsignado(entrenador != null ? entrenador.getNombres() + " " + entrenador.getApellidos() : null)
                .congeladoHasta(socio.congeladoEl(FechaNegocio.hoy()) ? socio.getCongeladoHasta() : null)
                .build();
    }
}
