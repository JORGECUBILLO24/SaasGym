package ni.edu.uam.GimnasioAPI.controllers;

import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.models.*;
import ni.edu.uam.GimnasioAPI.repositories.*;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;
import ni.edu.uam.GimnasioAPI.dto.ProgresoSemana;
import ni.edu.uam.GimnasioAPI.dto.ActualizarFotoRequest;
import ni.edu.uam.GimnasioAPI.dto.MembresiaOperacionResponse;
import ni.edu.uam.GimnasioAPI.dto.NotificacionOperacionResponse;
import ni.edu.uam.GimnasioAPI.dto.PagoOperacionResponse;
import ni.edu.uam.GimnasioAPI.util.FotoPerfilValidator;
import ni.edu.uam.GimnasioAPI.services.EjercicioCompletadoService;
import ni.edu.uam.GimnasioAPI.services.RutinaResponseMapper;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

@RestController
@RequestMapping("/api/operacion")
@RequiredArgsConstructor
public class OperacionController {
    private final UsuarioRepository usuarioRepository;
    private final SocioRepository socioRepository;
    private final PersonalRepository personalRepository;
    private final GimnasioRepository gimnasioRepository;
    private final PagoRepository pagoRepository;
    private final MembresiaSocioRepository membresiaRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final RutinaRepository rutinaRepository;
    private final NotificacionRepository notificacionRepository;
    private final NotificacionLecturaRepository notificacionLecturaRepository;
    private final EjercicioCompletadoService ejercicioCompletadoService;
    private final RutinaResponseMapper rutinaResponseMapper;
    private final AlcanceSucursal alcanceSucursal;

    @GetMapping("/me")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> perfilActual(Authentication auth) {
        Usuario usuario = usuarioAutenticado(auth);
        Map<String, Object> data = usuarioBase(usuario);
        socioRepository.findById(usuario.getId()).ifPresent(socio -> {
            data.put("nombres", socio.getNombres());
            data.put("apellidos", socio.getApellidos());
            data.put("telefono", socio.getTelefono());
            data.put("direccion", socio.getDireccion());
            data.put("estadoAcceso", socio.getEstadoAcceso());
            data.put("tipoMembresiaSiguienteId", socio.getTipoMembresiaSiguiente() != null
                    ? socio.getTipoMembresiaSiguiente().getId() : null);
            data.put("tipoMembresiaSiguiente", socio.getTipoMembresiaSiguiente() != null
                    ? socio.getTipoMembresiaSiguiente().getNombre() : null);
            data.put("sucursalId", socio.getSucursal() != null ? socio.getSucursal().getId() : null);
            data.put("sucursal", socio.getSucursal() != null ? socio.getSucursal().getNombre() : null);
            gimnasioRepository.findById(socio.getGimnasioId())
                    .ifPresent(gimnasio -> data.put("gimnasio", gimnasio.getNombreComercial()));
            data.put("tipo", "socio");
        });
        personalRepository.findById(usuario.getId()).ifPresent(personal -> {
            data.put("nombres", personal.getNombres());
            data.put("apellidos", personal.getApellidos());
            data.put("telefono", personal.getTelefono());
            data.put("especialidad", personal.getEspecialidad());
            data.put("sucursalId", personal.getSucursal() != null ? personal.getSucursal().getId() : null);
            data.put("sucursal", personal.getSucursal() != null ? personal.getSucursal().getNombre() : null);
            gimnasioRepository.findById(personal.getGimnasioId())
                    .ifPresent(gimnasio -> data.put("gimnasio", gimnasio.getNombreComercial()));
            data.put("tipo", "personal");
        });
        return ResponseEntity.ok(data);
    }

    @PutMapping("/me/foto")
    @Transactional
    public ResponseEntity<Map<String, Object>> actualizarFoto(
            @RequestBody ActualizarFotoRequest request, Authentication auth) {
        Usuario usuario = usuarioAutenticado(auth);
        usuario.setFotoUrl(FotoPerfilValidator.validar(request.getFotoUrl()));
        usuarioRepository.save(usuario);
        return ResponseEntity.ok(Map.of("fotoUrl",
                usuario.getFotoUrl() == null ? "" : usuario.getFotoUrl()));
    }

    @GetMapping("/recepcion/inicio")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> inicioRecepcion(Authentication auth) {
        Usuario actor = usuarioAutenticado(auth);
        LocalDate hoy = FechaNegocio.hoy();
        UUID suya = alcanceSucursal.sucursalRestringida(actor).orElse(null);
        List<MembresiaSocio> vencimientos = membresiaRepository
                .findByEstadoAndFechaVencimientoBetweenOrderByFechaVencimientoAsc("Activa", hoy, hoy.plusDays(15)).stream()
                .filter(m -> suya == null || (m.getSocio().getSucursal() != null && suya.equals(m.getSocio().getSucursal().getId()))).toList();
        Map<String, Object> data = new LinkedHashMap<>();
        long activas = suya == null ? membresiaRepository.contarSociosConAcceso(hoy) : membresiaRepository.contarSociosConAcceso(hoy, suya);
        data.put("sociosActivos", activas);
        data.put("membresiasActivas", activas);
        data.put("pagosRecientes", (suya == null ? pagoRepository.findTop8ByOrderByFechaTransaccionDesc()
                : pagoRepository.findTop8BySocio_Sucursal_IdOrderByFechaTransaccionDesc(suya)).stream()
                .map(PagoOperacionResponse::desde).toList());
        data.put("proximosVencimientos", vencimientos.stream().limit(8)
                .map(MembresiaOperacionResponse::desde).toList());
        return ResponseEntity.ok(data);
    }

    @GetMapping("/asistencias/recientes")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    @Transactional(readOnly = true)
    public ResponseEntity<List<Map<String, Object>>> asistenciasRecientes(Authentication auth) {
        Usuario actor = usuarioAutenticado(auth);
        return ResponseEntity.ok(alcanceSucursal.sucursalRestringida(actor)
                .map(asistenciaRepository::findTop50BySocio_Sucursal_IdOrderByFechaHoraDesc)
                .orElseGet(asistenciaRepository::findTop50ByOrderByFechaHoraDesc).stream()
                .map(this::asistenciaMap)
                .toList());
    }

    @GetMapping("/pagos")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    @Transactional(readOnly = true)
    public ResponseEntity<List<PagoOperacionResponse>> pagos(Authentication auth) {
        Usuario actor = usuarioAutenticado(auth);
        return ResponseEntity.ok(alcanceSucursal.sucursalRestringida(actor)
                .map(pagoRepository::findBySocio_Sucursal_IdOrderByFechaTransaccionDesc)
                .orElseGet(pagoRepository::findAllByOrderByFechaTransaccionDesc).stream()
                .map(PagoOperacionResponse::desde).toList());
    }

    // Historial de pagos de un socio: el personal ve el de cualquiera, el socio solo el suyo.
    @GetMapping("/pagos/socio/{socioId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA') "
            + "or @accesoSocio.esElMismo(authentication, #socioId)")
    @Transactional(readOnly = true)
    public ResponseEntity<List<PagoOperacionResponse>> pagosSocio(@PathVariable UUID socioId, Authentication auth) {
        Usuario actor = usuarioAutenticado(auth);
        exigirSocioVisible(actor, socioId);
        boolean paraPersonal = !actor.getId().equals(socioId);
        return ResponseEntity.ok(pagoRepository.findBySocioUsuarioIdOrderByFechaTransaccionDesc(socioId).stream()
                .map(pago -> PagoOperacionResponse.desde(pago, paraPersonal)).toList());
    }

    @GetMapping("/membresias")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    @Transactional(readOnly = true)
    public ResponseEntity<List<MembresiaOperacionResponse>> membresias(Authentication auth) {
        Usuario actor = usuarioAutenticado(auth);
        return ResponseEntity.ok(alcanceSucursal.sucursalRestringida(actor)
                .map(membresiaRepository::findBySocio_Sucursal_IdOrderByFechaVencimientoAsc)
                .orElseGet(membresiaRepository::findAllByOrderByFechaVencimientoAsc).stream()
                .map(MembresiaOperacionResponse::desde).toList());
    }

    @GetMapping("/notificaciones")
    @Transactional(readOnly = true)
    public ResponseEntity<List<NotificacionOperacionResponse>> notificaciones(Authentication auth) {
        Usuario usuario = usuarioAutenticado(auth);
        Set<UUID> leidasPorUsuario = notificacionLecturaRepository.findLeidasPorUsuario(
                usuario.getId(), usuario.getGimnasioId());
        return ResponseEntity.ok(notificacionRepository.findByUsuarioIdOrUsuarioIsNullOrderByFechaCreacionDesc(usuario.getId()).stream()
                .map(notificacion -> NotificacionOperacionResponse.desde(
                        notificacion,
                        notificacion.getUsuario() == null
                                ? leidasPorUsuario.contains(notificacion.getId())
                                : Boolean.TRUE.equals(notificacion.getLeida())))
                .toList());
    }

    @PatchMapping("/notificaciones/{id}/leer")
    @Transactional
    public ResponseEntity<NotificacionOperacionResponse> marcarLeida(@PathVariable UUID id, Authentication auth) {
        Usuario usuario = usuarioAutenticado(auth);
        Notificacion notificacion = notificacionRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Notificación no encontrada"));
        // Las globales (sin usuario) las puede leer cualquiera; las personales, solo su dueño.
        // 404 y no 403: confirmar que el id existe ya filtraria informacion de otra persona.
        if (notificacion.getUsuario() != null && !notificacion.getUsuario().getId().equals(usuario.getId())) {
            throw new RecursoNoEncontradoException("Notificación no encontrada");
        }
        if (notificacion.getUsuario() == null) {
            notificacionLecturaRepository.marcarLeida(
                    notificacion.getId(), usuario.getId(), notificacion.getGimnasioId());
            return ResponseEntity.ok(NotificacionOperacionResponse.desde(notificacion, true));
        }
        notificacion.setLeida(true);
        return ResponseEntity.ok(NotificacionOperacionResponse.desde(notificacionRepository.save(notificacion)));
    }

    // El entrenador solo consulta rutinas de socios de su sucursal.
    @GetMapping("/socio/{socioId}/rutinas")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA') "
            + "or @accesoSocio.esElMismo(authentication, #socioId) "
            + "or @accesoSocio.entrenadorDeSucursal(authentication, #socioId)")
    @Transactional(readOnly = true)
    public ResponseEntity<List<Map<String, Object>>> rutinasSocio(@PathVariable UUID socioId, Authentication auth) {
        exigirSocioVisible(usuarioAutenticado(auth), socioId);
        return ResponseEntity.ok(Rutina.vigentesPrimero(rutinaRepository.findBySocioUsuarioIdOrderByFechaAsignacionDesc(socioId))
                .stream().map(this::rutinaMap).toList());
    }

    @GetMapping("/entrenador/perfil")
    @PreAuthorize("hasAnyRole('ADMIN', 'ENTRENADOR')")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> perfilEntrenador(Authentication auth) {
        Usuario usuario = usuarioAutenticado(auth);
        Personal personal = personalRepository.findById(usuario.getId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Entrenador no encontrado"));
        Map<String, Object> data = usuarioBase(usuario);
        data.put("nombres", personal.getNombres());
        data.put("apellidos", personal.getApellidos());
        data.put("telefono", personal.getTelefono());
        data.put("especialidad", personal.getEspecialidad());
        data.put("sucursalId", personal.getSucursal() != null ? personal.getSucursal().getId() : null);
        data.put("sucursal", personal.getSucursal() != null ? personal.getSucursal().getNombre() : null);
        data.put("rutinasCreadas", rutinaRepository.findByEntrenadorUsuarioIdOrderByFechaAsignacionDesc(usuario.getId()).size());
        return ResponseEntity.ok(data);
    }

    @GetMapping("/entrenador/dashboard")
    @PreAuthorize("hasAnyRole('ADMIN', 'ENTRENADOR')")
    @Transactional(readOnly = true)
    public ResponseEntity<Map<String, Object>> dashboardEntrenador(Authentication auth) {
        Usuario usuario = usuarioAutenticado(auth);
        List<Rutina> rutinas = rutinaRepository.findByEntrenadorUsuarioIdOrderByFechaAsignacionDesc(usuario.getId());
        long clientesSucursal = sociosVisiblesPara(usuario).size();
        long clientesConRutina = rutinas.stream().map(r -> r.getSocio().getUsuarioId()).distinct().count();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("clientesAsignados", clientesSucursal);
        data.put("rutinasCreadas", rutinas.size());
        data.put("evaluacionesPendientes", clientesConRutina);
        data.put("rutinasRecientes", rutinas.stream().limit(8).map(this::rutinaMap).toList());
        return ResponseEntity.ok(data);
    }

    @GetMapping("/entrenador/clientes")
    @PreAuthorize("hasAnyRole('ADMIN', 'ENTRENADOR')")
    @Transactional(readOnly = true)
    public ResponseEntity<List<Map<String, Object>>> clientesEntrenador(Authentication auth) {
        Usuario usuario = usuarioAutenticado(auth);
        return ResponseEntity.ok(sociosVisiblesPara(usuario).stream()
                .map(this::socioMap)
                .toList());
    }

    // Un entrenador solo ve/atiende socios de su misma sucursal.
    // El admin (o un entrenador sin sucursal asignada) ve a todos los socios.
    private UUID sucursalDelEntrenador(Usuario usuario) {
        if (!"ROLE_ENTRENADOR".equals(usuario.getRol().getNombre())) {
            return null;
        }
        return personalRepository.findById(usuario.getId())
                .map(Personal::getSucursal)
                .map(Sucursal::getId)
                .orElse(null);
    }

    private List<Socio> sociosVisiblesPara(Usuario usuario) {
        UUID sucursalId = sucursalDelEntrenador(usuario);
        return sucursalId == null ? socioRepository.findAll() : socioRepository.findBySucursal_Id(sucursalId);
    }

    private Usuario usuarioAutenticado(Authentication auth) {
        if (auth == null || auth.getName() == null) throw new NoAutenticadoException("Usuario no autenticado");
        return usuarioRepository.findByEmail(auth.getName()).orElseThrow(() -> new NoAutenticadoException("Usuario no encontrado"));
    }

    private boolean visible(Usuario actor, Socio socio) {
        return alcanceSucursal.alcanzaSocio(actor, socio);
    }

    private void exigirSocioVisible(Usuario actor, UUID socioId) {
        Socio socio = socioRepository.findById(socioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
        if ("ROLE_SOCIO".equals(actor.getRol().getNombre()) && actor.getId().equals(socioId)) return;
        if (!visible(actor, socio)) throw new RecursoNoEncontradoException("Socio no encontrado");
    }

    private Map<String, Object> usuarioBase(Usuario usuario) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", usuario.getId());
        data.put("email", usuario.getEmail());
        data.put("rol", usuario.nombreRol());
        data.put("activo", usuario.getActivo());
        data.put("fotoUrl", usuario.getFotoUrl());
        return data;
    }

    private Map<String, Object> socioMap(Socio socio) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", socio.getUsuarioId());
        data.put("nombres", socio.getNombres());
        data.put("apellidos", socio.getApellidos());
        data.put("telefono", socio.getTelefono());
        data.put("sucursalId", socio.getSucursal() != null ? socio.getSucursal().getId() : null);
        data.put("sucursal", socio.getSucursal() != null ? socio.getSucursal().getNombre() : null);
        data.put("estadoAcceso", socio.getEstadoAcceso());
        data.put("email", socio.getUsuario().getEmail());
        data.put("fotoUrl", socio.getUsuario().getFotoUrl());
        return data;
    }

    private Map<String, Object> asistenciaMap(Asistencia asistencia) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("id", asistencia.getId());
        data.put("socioId", asistencia.getSocio().getUsuarioId());
        data.put("socio", asistencia.getSocio().getNombres() + " " + asistencia.getSocio().getApellidos());
        data.put("fechaHora", FechaNegocio.enElGimnasio(asistencia.getFechaHora()));
        data.put("estado", asistencia.getEstadoAcceso());
        return data;
    }

    private Map<String, Object> rutinaMap(Rutina rutina) {
        ProgresoSemana progresoSemana = ejercicioCompletadoService.calcularProgreso(rutina);
        return rutinaResponseMapper.mapear(rutina, progresoSemana);
    }

}
