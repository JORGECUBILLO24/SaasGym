package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ConversacionDtos.*;
import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.*;
import ni.edu.uam.GimnasioAPI.repositories.*;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

@Service
@RequiredArgsConstructor
public class MensajeriaService {
    private final ConversacionRepository conversacionRepository;
    private final MensajeConversacionRepository mensajeRepository;
    private final SocioRepository socioRepository;
    private final PersonalRepository personalRepository;
    private final UsuarioRepository usuarioRepository;
    private final SocioDeSesion socioDeSesion;
    private final AlcanceSucursal alcanceSucursal;

    @Transactional
    public ConversacionResponse abrir(Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        Personal entrenador = socio.entrenadorVigente();
        if (entrenador == null) {
            throw new ReglaNegocioException("Tu gimnasio aún no te asigna entrenador");
        }
        if (!Boolean.TRUE.equals(entrenador.getUsuario().getActivo())) {
            throw new ReglaNegocioException("El entrenador asignado está desactivado");
        }
        validarMismaSucursal(socio, entrenador);
        Optional<Conversacion> existente = conversacionRepository.findBySocio_UsuarioIdAndActivaTrue(socio.getUsuarioId());
        Conversacion conversacion = existente.orElseGet(() -> nueva(socio, entrenador));
        if (!Objects.equals(conversacion.getEntrenador().getUsuarioId(), entrenador.getUsuarioId())) {
            conversacion.setActiva(false);
            // Se escribe ya: si no, la nueva se inserta antes y la base ve dos activas.
            conversacionRepository.saveAndFlush(conversacion);
            conversacion = nueva(socio, entrenador);
        }
        return mapear(conversacion, usuarioActual(auth).getId());
    }

    @Transactional(readOnly = true)
    public List<ConversacionResponse> listar(Authentication auth) {
        Usuario usuario = usuarioActual(auth);
        String rol = usuario.nombreRol();
        List<Conversacion> conversaciones;
        if ("ROLE_SOCIO".equals(rol)) {
            Socio socio = socioDeSesion.obtener(auth);
            conversaciones = conversacionRepository.findBySocio_UsuarioId(socio.getUsuarioId());
        } else if ("ROLE_ENTRENADOR".equals(rol)) {
            conversaciones = delEntrenador(usuario.getId());
        } else {
            throw new AccesoDenegadoException("Solo socios y entrenadores pueden ver conversaciones");
        }
        return conversaciones.stream()
                .sorted(Comparator.comparing(Conversacion::getUltimoMensajeEn,
                        Comparator.nullsLast(Comparator.reverseOrder())))
                .map(c -> mapear(c, usuario.getId()))
                .toList();
    }

    /**
     * Los últimos 50, o los posteriores a la hora indicada. Los que siguen sin leer vienen siempre:
     * uno puede guardarse después que otro de hora posterior, y así ninguno se salta.
     */
    @Transactional(readOnly = true)
    public List<MensajeResponse> mensajes(UUID conversacionId, Instant despues, Authentication auth) {
        conversacionParticipada(conversacionId, auth);
        List<MensajeConversacion> mensajes;
        if (despues != null) {
            mensajes = mensajeRepository.findByConversacion_IdAndEnviadoEnAfterOrderByEnviadoEnAsc(conversacionId, despues);
        } else {
            mensajes = mensajeRepository.findByConversacion_IdOrderByEnviadoEnDesc(conversacionId, PageRequest.of(0, 50));
        }
        Map<UUID, MensajeConversacion> sinRepetir = new LinkedHashMap<>();
        mensajes.forEach(m -> sinRepetir.put(m.getId(), m));
        mensajeRepository.findByConversacion_IdAndAutor_IdNotAndLeidoEnIsNull(conversacionId, usuarioActual(auth).getId())
                .forEach(m -> sinRepetir.put(m.getId(), m));
        return sinRepetir.values().stream()
                .sorted(Comparator.comparing(MensajeConversacion::getEnviadoEn).thenComparing(MensajeConversacion::getId))
                .map(this::mapearMensaje)
                .toList();
    }

    @Transactional
    public MensajeResponse enviar(UUID conversacionId, EnviarMensajeRequest request, Authentication auth) {
        Conversacion c = conversacionParticipada(conversacionId, auth);
        if (!Boolean.TRUE.equals(c.getActiva())) {
            throw new AccesoDenegadoException("La conversación está en solo lectura");
        }
        Usuario usuario = usuarioActual(auth);
        if (!atiende(c.getEntrenador())) {
            throw new AccesoDenegadoException("La conversación está en solo lectura");
        }
        String texto = request.texto() == null ? "" : request.texto().trim();
        if (texto.isEmpty()) throw new ReglaNegocioException("El mensaje no puede estar vacío");
        if (texto.length() > 1000) throw new ReglaNegocioException("El mensaje no puede superar 1000 caracteres");

        MensajeConversacion mensaje = new MensajeConversacion();
        mensaje.setConversacion(c);
        mensaje.setAutor(usuario);
        mensaje.setAutorRol(usuario.nombreRol());
        mensaje.setTexto(texto);
        mensaje.setEnviadoEn(Instant.now());
        mensaje.setGimnasioId(c.getGimnasioId());
        mensajeRepository.save(mensaje);
        c.setUltimoMensajeEn(mensaje.getEnviadoEn());
        conversacionRepository.save(c);
        return mapearMensaje(mensaje);
    }

    /** Solo los indicados: los que quien lee tuvo en pantalla. */
    @Transactional
    public void marcarLeidos(UUID conversacionId, List<UUID> mensajeIds, Authentication auth) {
        conversacionParticipada(conversacionId, auth);
        Usuario usuario = usuarioActual(auth);
        Instant ahora = Instant.now();
        List<MensajeConversacion> pendientes = mensajeRepository
                .findByConversacion_IdAndIdInAndAutor_IdNotAndLeidoEnIsNull(conversacionId, mensajeIds, usuario.getId());
        pendientes.forEach(m -> m.setLeidoEn(ahora));
        mensajeRepository.saveAll(pendientes);
    }

    /** Solo cuenta chats que se pueden abrir: un contador que no se puede bajar sobra. */
    @Transactional(readOnly = true)
    public NoLeidosResponse noLeidos(Authentication auth) {
        Usuario usuario = usuarioActual(auth);
        List<Conversacion> conversaciones = "ROLE_SOCIO".equals(usuario.nombreRol())
                ? conversacionRepository.findBySocio_UsuarioIdAndActivaTrue(usuario.getId())
                        .filter(c -> atiende(c.getEntrenador()) && validarSucursalesIguales(c.getSocio(), c.getEntrenador()))
                        .stream().toList()
                : delEntrenador(usuario.getId());
        List<UUID> ids = conversaciones.stream().map(Conversacion::getId).toList();
        long total = ids.isEmpty() ? 0 : mensajeRepository
                .countByConversacion_IdInAndAutor_IdNotAndLeidoEnIsNull(ids, usuario.getId());
        return new NoLeidosResponse(total);
    }

    @Transactional
    public void asignarEntrenador(UUID socioId, AsignarEntrenadorRequest request, Authentication auth) {
        Usuario actor = usuarioActual(auth);
        Socio socio = socioRepository.findById(socioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
        if (!alcanceSucursal.alcanzaSocio(actor, socio)) {
            throw new AccesoDenegadoException("El socio no pertenece a tu sucursal");
        }
        Personal entrenador = null;
        if (request.entrenadorId() != null) {
            entrenador = personalRepository.findById(request.entrenadorId())
                    .orElseThrow(() -> new RecursoNoEncontradoException("Entrenador no encontrado"));
            if (!entrenador.esEntrenador()) {
                throw new ReglaNegocioException("Esa persona no es entrenadora del gimnasio");
            }
            if (!Boolean.TRUE.equals(entrenador.getUsuario().getActivo())) {
                throw new ReglaNegocioException("El entrenador está desactivado");
            }
            if (!alcanceSucursal.alcanza(actor, entrenador.getSucursal() == null ? null : entrenador.getSucursal().getId())
                    || !validarSucursalesIguales(socio, entrenador)) {
                throw new AccesoDenegadoException("El entrenador no pertenece a la sucursal del socio");
            }
        }
        Personal anterior = socio.getEntrenadorAsignado();
        if (Objects.equals(anterior == null ? null : anterior.getUsuarioId(),
                entrenador == null ? null : entrenador.getUsuarioId())) return;
        conversacionRepository.findBySocio_UsuarioIdAndActivaTrue(socioId).ifPresent(c -> {
            c.setActiva(false);
            conversacionRepository.save(c);
        });
        socio.setEntrenadorAsignado(entrenador);
        socioRepository.save(socio);
    }

    /** Las que ve el entrenador: activas y de socios de su sucursal. */
    private List<Conversacion> delEntrenador(UUID entrenadorId) {
        return conversacionRepository.findByEntrenador_UsuarioIdAndActivaTrue(entrenadorId).stream()
                .filter(c -> validarSucursalesIguales(c.getSocio(), c.getEntrenador()))
                .toList();
    }

    private static boolean atiende(Personal entrenador) {
        return entrenador.esEntrenador() && Boolean.TRUE.equals(entrenador.getUsuario().getActivo());
    }

    private Conversacion nueva(Socio socio, Personal entrenador) {
        Conversacion c = new Conversacion();
        c.setGimnasioId(socio.getGimnasioId());
        c.setSocio(socio);
        c.setEntrenador(entrenador);
        c.setActiva(true);
        c.setCreadaEn(Instant.now());
        return conversacionRepository.save(c);
    }

    private Conversacion conversacionParticipada(UUID id, Authentication auth) {
        Conversacion c = conversacionRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Conversación no encontrada"));
        Usuario usuario = usuarioActual(auth);
        boolean participa = c.getSocio().getUsuarioId().equals(usuario.getId())
                || c.getEntrenador().getUsuarioId().equals(usuario.getId());
        if (!participa) throw new RecursoNoEncontradoException("Conversación no encontrada");
        if ("ROLE_ENTRENADOR".equals(usuario.nombreRol())
                && c.getEntrenador().getSucursal() != null
                && c.getSocio().getSucursal() != null
                && !Objects.equals(c.getEntrenador().getSucursal().getId(), c.getSocio().getSucursal().getId())) {
            throw new RecursoNoEncontradoException("Conversación no encontrada");
        }
        return c;
    }

    private Usuario usuarioActual(Authentication auth) {
        if (auth == null || auth.getName() == null) throw new RecursoNoEncontradoException("Sesión no encontrada");
        return usuarioRepository.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new RecursoNoEncontradoException("Sesión no encontrada"));
    }

    private void validarMismaSucursal(Socio socio, Personal entrenador) {
        if (!validarSucursalesIguales(socio, entrenador)
                && socio.getSucursal() != null && entrenador.getSucursal() != null) {
            throw new AccesoDenegadoException("Entrenador y socio deben estar en la misma sucursal");
        }
    }

    private boolean validarSucursalesIguales(Socio socio, Personal entrenador) {
        if (socio.getSucursal() == null || entrenador.getSucursal() == null) return true;
        return Objects.equals(socio.getSucursal().getId(), entrenador.getSucursal().getId());
    }

    private ConversacionResponse mapear(Conversacion c, UUID lectorId) {
        List<MensajeConversacion> ultimos = mensajeRepository
                .findByConversacion_IdOrderByEnviadoEnDesc(c.getId(), PageRequest.of(0, 1));
        String ultimo = ultimos.isEmpty() ? null : ultimos.get(0).getTexto();
        long noLeidos = mensajeRepository
                .countByConversacion_IdInAndAutor_IdNotAndLeidoEnIsNull(List.of(c.getId()), lectorId);
        Socio socio = c.getSocio();
        Personal entrenador = c.getEntrenador();
        return new ConversacionResponse(c.getId(), socio.getUsuarioId(),
                socio.getNombres() + " " + socio.getApellidos(),
                entrenador.getUsuarioId(),
                entrenador.getNombres() + " " + entrenador.getApellidos(),
                Boolean.TRUE.equals(c.getActiva()), c.getCreadaEn(), c.getUltimoMensajeEn(), ultimo, noLeidos);
    }

    private MensajeResponse mapearMensaje(MensajeConversacion m) {
        return new MensajeResponse(m.getId(), m.getAutor().getId(), m.getAutorRol(),
                m.getTexto(), m.getEnviadoEn(), m.getLeidoEn());
    }
}
