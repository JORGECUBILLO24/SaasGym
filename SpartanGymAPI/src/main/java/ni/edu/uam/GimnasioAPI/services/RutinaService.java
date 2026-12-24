package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ProgresoSemana;
import ni.edu.uam.GimnasioAPI.dto.RutinaRequest;
import ni.edu.uam.GimnasioAPI.models.*;
import ni.edu.uam.GimnasioAPI.repositories.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.core.Authentication;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RutinaService {

    private final RutinaRepository rutinaRepository;
    private final PersonalRepository personalRepository;
    private final UsuarioRepository usuarioRepository;
    private final SocioRepository socioRepository;
    private final ConversacionRepository conversacionRepository;
    private final EjercicioRepository ejercicioRepository;
    private final NotificacionService notificacionService;
    private final EjercicioCompletadoService ejercicioCompletadoService;
    private final RutinaResponseMapper rutinaResponseMapper;

    private static final DateTimeFormatter FECHA_CORREO = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listarRutinas() {
        return Rutina.vigentesPrimero(rutinaRepository.findByQuitadaEnIsNull()).stream()
                .map(this::mapearRutina)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listarRutinas(Authentication auth) {
        if (auth == null || auth.getName() == null) {
            return List.of();
        }
        UUID usuarioId = usuarioRepository.findByEmailIgnoreCase(auth.getName())
                .map(Usuario::getId)
                .orElse(null);
        if (usuarioId == null) {
            return List.of();
        }
        boolean rolEntrenador = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ENTRENADOR".equals(a.getAuthority()));
        if (!rolEntrenador) {
            return listarRutinas();
        }
        Personal entrenador = personalRepository.findById(usuarioId).orElse(null);
        if (entrenador == null) return List.of();
        UUID sucursalId = entrenador.getSucursal() != null ? entrenador.getSucursal().getId() : null;
        if (sucursalId == null) {
            return List.of();
        }
        return Rutina.vigentesPrimero(rutinaRepository.findByQuitadaEnIsNull()).stream()
                .filter(rutina -> rutina.getSocio().getSucursal() != null
                        && sucursalId.equals(rutina.getSocio().getSucursal().getId()))
                .map(this::mapearRutina)
                .toList();
    }

    /** Deja de verse; no se borra, así que lo que el socio entrenó con ella queda. */
    @Transactional
    public void quitar(UUID id, Authentication auth) {
        Rutina rutina = rutinaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Rutina no encontrada"));
        exigirSucursal(rutina, auth);
        if (rutina.getQuitadaEn() == null) {
            rutina.setQuitadaEn(java.time.Instant.now());
        }
    }

    private Rutina vigente(UUID id) {
        return rutinaRepository.findById(id)
                .filter(rutina -> rutina.getQuitadaEn() == null)
                .orElseThrow(() -> new RecursoNoEncontradoException("Rutina no encontrada"));
    }

    /** Un entrenador solo toca las rutinas de socios de su sucursal. */
    private void exigirSucursal(Rutina rutina, Authentication auth) {
        boolean entrenador = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ENTRENADOR".equals(a.getAuthority()));
        if (!entrenador) {
            return;
        }
        UUID usuarioId = usuarioRepository.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new NoAutenticadoException("Usuario autenticado no encontrado"))
                .getId();
        Personal personal = personalRepository.findById(usuarioId)
                .orElseThrow(() -> new NoAutenticadoException("Entrenador no encontrado"));
        UUID sucursal = personal.getSucursal() == null ? null : personal.getSucursal().getId();
        UUID sucursalSocio = rutina.getSocio().getSucursal() == null ? null : rutina.getSocio().getSucursal().getId();
        if (sucursal == null || !sucursal.equals(sucursalSocio)) {
            throw new AccesoDenegadoException("La rutina no pertenece a tu sucursal");
        }
    }

    @Transactional
    public void actualizarImagen(UUID id, String imagenUrl) {
        Rutina rutina = vigente(id);
        rutina.setImagenUrl(ni.edu.uam.GimnasioAPI.util.FotoPerfilValidator.validar(imagenUrl));
        rutinaRepository.save(rutina);
    }

    @Transactional
    public Rutina crearRutinaPersonalizada(RutinaRequest request) {
        validarRutina(request);

        Personal entrenador = personalRepository.findById(request.getIdEntrenador())
                .orElseThrow(() -> new RecursoNoEncontradoException("Entrenador no encontrado"));

        Socio socio = socioRepository.findById(request.getIdSocio())
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));

        validarMismaSucursal(entrenador, socio);
        asignarEntrenadorSiNoTiene(socio, entrenador);

        Rutina guardada = rutinaRepository.save(construirRutina(request, socio, entrenador, false));
        notificarRutinaAsignada(guardada);
        return guardada;
    }

    @Transactional
    public Map<String, Object> actualizarRutina(UUID id, RutinaRequest request, Authentication auth) {
        Rutina actual = vigente(id);
        exigirSucursal(actual, auth);
        // No se permite cambiar el socio ni el entrenador mediante una edición.
        request.setIdSocio(actual.getSocio().getUsuarioId());
        request.setIdEntrenador(actual.getEntrenador().getUsuarioId());
        request.setEsGlobal(actual.getEsGlobal());
        validarRutina(request);
        Rutina cambios = construirRutina(request, actual.getSocio(), actual.getEntrenador(),
                Boolean.TRUE.equals(actual.getEsGlobal()));
        actual.setNombre(cambios.getNombre());
        actual.setTipoRutina(cambios.getTipoRutina());
        actual.setGeneroObjetivo(cambios.getGeneroObjetivo());
        actual.setFechaInicio(cambios.getFechaInicio());
        actual.setFechaFin(cambios.getFechaFin());
        actual.setObjetivo(cambios.getObjetivo());
        actual.setNotas(cambios.getNotas());
        actual.getDetalles().clear();
        rutinaRepository.flush();
        cambios.getDetalles().forEach(detalle -> { detalle.setRutina(actual); actual.getDetalles().add(detalle); });
        return mapearRutina(rutinaRepository.saveAndFlush(actual));
    }

    @Transactional
    public Map<String, Object> crearRutinaGlobal(RutinaRequest request) {
        validarRutina(request);

        Personal entrenador = personalRepository.findById(request.getIdEntrenador())
                .orElseThrow(() -> new RecursoNoEncontradoException("Entrenador no encontrado"));

        // Si quien asigna es un entrenador, la rutina global solo alcanza a los socios de su sucursal.
        UUID sucursalEntrenador = entrenador.esEntrenador() && entrenador.getSucursal() != null
                ? entrenador.getSucursal().getId()
                : null;

        List<Socio> sociosActivos = socioRepository.findAll().stream()
                .filter(socio -> socio.getUsuario() != null)
                .filter(socio -> Boolean.TRUE.equals(socio.getUsuario().getActivo()))
                .filter(socio -> sucursalEntrenador == null
                        || (socio.getSucursal() != null && sucursalEntrenador.equals(socio.getSucursal().getId())))
                .toList();

        if (sociosActivos.isEmpty()) {
            throw new ReglaNegocioException("No hay socios activos para asignar la rutina global");
        }

        List<Rutina> guardadas = new ArrayList<>();
        for (Socio socio : sociosActivos) {
            asignarEntrenadorSiNoTiene(socio, entrenador);
            Rutina guardada = rutinaRepository.save(construirRutina(request, socio, entrenador, true));
            guardadas.add(guardada);
            notificarRutinaAsignada(guardada);
        }

        Map<String, Object> resumen = new LinkedHashMap<>();
        resumen.put("rutinasCreadas", guardadas.size());
        resumen.put("mensaje", "Rutina global asignada correctamente");
        resumen.put("rutinas", guardadas.stream().map(this::mapearRutina).toList());
        return resumen;
    }

    private void validarRutina(RutinaRequest request) {
        if (request.getDetalles() == null || request.getDetalles().isEmpty()) {
            throw new ReglaNegocioException("La rutina debe incluir al menos un ejercicio");
        }
        if (request.getIdEntrenador() == null) {
            throw new ReglaNegocioException("Selecciona un entrenador");
        }
        if (!Boolean.TRUE.equals(request.getEsGlobal()) && request.getIdSocio() == null) {
            throw new ReglaNegocioException("Selecciona un socio para la rutina personal");
        }
        if (request.getFechaInicio() != null && request.getFechaFin() != null && request.getFechaFin().isBefore(request.getFechaInicio())) {
            throw new ReglaNegocioException("La fecha final no puede ser anterior a la fecha inicial");
        }
    }

    private Rutina construirRutina(RutinaRequest request, Socio socio, Personal entrenador, boolean esGlobal) {
        Rutina rutina = new Rutina();
        rutina.setEntrenador(entrenador);
        rutina.setSocio(socio);
        rutina.setImagenUrl(ni.edu.uam.GimnasioAPI.util.FotoPerfilValidator.validar(request.getImagenUrl()));
        rutina.setNombre(conTilde(textoOpcional(request.getNombre(), nombreRutinaDefault(request))));
        rutina.setTipoRutina(textoOpcional(request.getTipoRutina(), "General"));
        rutina.setGeneroObjetivo(textoOpcional(request.getGeneroObjetivo(), "Todos"));
        rutina.setEsGlobal(esGlobal);
        rutina.setFechaInicio(request.getFechaInicio());
        rutina.setFechaFin(request.getFechaFin());
        rutina.setObjetivo(textoOpcional(request.getObjetivo(), "Plan de entrenamiento"));
        rutina.setNotas(limpiarTexto(request.getNotas()));
        rutina.setFechaAsignacion(LocalDateTime.now());

        List<RutinaDetalle> detalles = request.getDetalles().stream().map(dto -> {
            Ejercicio ejercicio = ejercicioRepository.findById(dto.getIdEjercicio())
                    .orElseThrow(() -> new RecursoNoEncontradoException("Ejercicio no encontrado con ID: " + dto.getIdEjercicio()));

            RutinaDetalle detalle = new RutinaDetalle();
            detalle.setRutina(rutina);
            detalle.setEjercicio(ejercicio);
            detalle.setSeries(dto.getSeries());
            detalle.setRepeticiones(dto.getRepeticiones());
            detalle.setTipoEjercicio(textoOpcional(dto.getTipoEjercicio(), "Fuerza"));
            detalle.setDiaProgramado(dto.getDiaProgramado());
            detalle.setDiaSemana(dto.getDiaSemana());
            detalle.setPesoSugeridoKg(dto.getPesoSugeridoKg());
            detalle.setVelocidadNivel(dto.getVelocidadNivel());
            detalle.setInclinacion(dto.getInclinacion());
            detalle.setDuracionSegundos(dto.getDuracionSegundos());
            detalle.setDistanciaMetros(dto.getDistanciaMetros());
            detalle.setTiempoDescansoSegundos(dto.getTiempoDescansoSegundos());
            detalle.setNotas(limpiarTexto(dto.getNotas()));
            detalle.setOrden(dto.getOrden());

            return detalle;
        }).collect(Collectors.toList());

        exigirUnaVezPorDia(detalles);
        rutina.setDetalles(detalles);
        return rutina;
    }

    /** El mismo ejercicio puede ir en varios días, no dos veces en uno. Sin día es que toca todos. */
    private static void exigirUnaVezPorDia(List<RutinaDetalle> detalles) {
        Map<Long, List<Integer>> diasDeCada = new LinkedHashMap<>();
        for (RutinaDetalle detalle : detalles) {
            List<Integer> dias = diasDeCada.computeIfAbsent(detalle.getEjercicio().getId(), id -> new ArrayList<>());
            Integer dia = detalle.getDiaSemana();
            if (!dias.isEmpty() && (dia == null || dias.contains(null) || dias.contains(dia))) {
                throw new ReglaNegocioException("«" + detalle.getEjercicio().getNombre()
                        + "» está dos veces el mismo día. Déjalo una sola vez.");
            }
            dias.add(dia);
        }
    }

    /** El tipo viaja como "Definicion"; en un nombre que se lee se escribe con tilde. */
    private static String conTilde(String nombre) {
        return nombre == null ? null : nombre.replaceAll("(?<!\\p{L})([Dd])efinicion(?!\\p{L})", "$1efinición");
    }

    private String nombreRutinaDefault(RutinaRequest request) {
        String genero = textoOpcional(request.getGeneroObjetivo(), "Todos");
        String tipo = textoOpcional(request.getTipoRutina(), "General");
        return "Rutina " + genero.toLowerCase() + " - " + tipo;
    }

    private void notificarRutinaAsignada(Rutina rutina) {
        Usuario usuario = rutina.getSocio().getUsuario();
        String nombreSocio = rutina.getSocio().getNombres() + " " + rutina.getSocio().getApellidos();
        String mensaje = "Nueva rutina agregada: " + rutina.getNombre();

        notificacionService.registrarNotificacion(usuario, "RUTINA", "Nueva rutina agregada", mensaje);
        notificacionService.enviarCorreoRutinaAsignada(
                rutina.getSocio().getGimnasioId(),
                usuario != null ? usuario.getEmail() : null,
                nombreSocio,
                rutina.getNombre(),
                rutina.getObjetivo(),
                rutina.getEntrenador().getNombres() + " " + rutina.getEntrenador().getApellidos(),
                rutina.getDetalles().size(),
                fechaTexto(rutina.getFechaInicio()),
                fechaTexto(rutina.getFechaFin()),
                Boolean.TRUE.equals(rutina.getEsGlobal())
        );
    }

    // Un entrenador solo puede asignar rutinas a socios de su misma sucursal.
    // El admin no tiene esta restriccion.
    private void validarMismaSucursal(Personal entrenador, Socio socio) {
        if (!entrenador.esEntrenador()) {
            return;
        }
        UUID sucursalEntrenador = entrenador.getSucursal() != null ? entrenador.getSucursal().getId() : null;
        UUID sucursalSocio = socio.getSucursal() != null ? socio.getSucursal().getId() : null;
        if (sucursalEntrenador == null || !sucursalEntrenador.equals(sucursalSocio)) {
            throw new AccesoDenegadoException("El socio no pertenece a tu sucursal. Solo puedes asignar rutinas a socios de tu gimnasio.");
        }
    }

    /** Una rutina también la crea administración: eso no la convierte en entrenadora del socio. */
    private void asignarEntrenadorSiNoTiene(Socio socio, Personal entrenador) {
        if (entrenador.esEntrenador() && socio.entrenadorVigente() == null) {
            conversacionRepository.findBySocio_UsuarioIdAndActivaTrue(socio.getUsuarioId()).ifPresent(conversacion -> {
                conversacion.setActiva(false);
                conversacionRepository.save(conversacion);
            });
            socio.setEntrenadorAsignado(entrenador);
            socioRepository.save(socio);
        }
    }

    private String fechaTexto(LocalDate fecha) {
        return fecha == null ? "Sin fecha definida" : fecha.format(FECHA_CORREO);
    }

    private String textoOpcional(String valor, String respaldo) {
        String limpio = limpiarTexto(valor);
        return limpio == null || limpio.isBlank() ? respaldo : limpio;
    }

    private String limpiarTexto(String valor) {
        return valor == null ? null : valor.trim();
    }

    private Map<String, Object> mapearRutina(Rutina rutina) {
        ProgresoSemana progresoSemana = ejercicioCompletadoService.calcularProgreso(rutina);
        return rutinaResponseMapper.mapear(rutina, progresoSemana);
    }
}
