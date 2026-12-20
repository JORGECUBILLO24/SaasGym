package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.DiaCierreRequest;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.DiaCierreResponse;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.MiRachaResponse;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RachaRecepcion;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RecompensaRequest;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RecompensaResponse;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RecompensaSocio;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.models.DiaCierre;
import ni.edu.uam.GimnasioAPI.models.RecompensaRacha;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.AsistenciaRepository;
import ni.edu.uam.GimnasioAPI.repositories.DiaCierreRepository;
import ni.edu.uam.GimnasioAPI.repositories.RecompensaRachaRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Racha de asistencia: días con al menos una entrada permitida al gimnasio; se gana con una
 * semana de ir y se pierde con tres días sin ir en el mismo mes. Se calcula con
 * las asistencias (no se guarda aparte), así siempre coincide con lo que registró recepción
 * o el QR. Las recompensas son opcionales: si el admin no define ninguna, solo hay llama.
 */
@Service
@RequiredArgsConstructor
public class RachaService {

    static final Set<String> TIPOS = Set.of("DESCUENTO", "PREMIO", "MENSAJE");

    private final RecompensaRachaRepository recompensaRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final SocioDeSesion socioDeSesion;
    private final DiaCierreRepository diaCierreRepository;

    // ─── Socio ─────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public MiRachaResponse miRacha(Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        return calcular(socio.getUsuarioId());
    }

    // ─── Recepción ─────────────────────────────────────────────────────────

    /** Racha de un socio para su ficha en recepción. Quién puede verla lo decide el controlador. */
    @Transactional(readOnly = true)
    public RachaRecepcion rachaDeSocio(UUID socioId) {
        MiRachaResponse r = calcular(socioId);
        List<RecompensaResponse> alcanzadas = r.recompensas().stream()
                .filter(RecompensaSocio::alcanzada)
                .map(RecompensaSocio::recompensa)
                .toList();
        return new RachaRecepcion(r.racha(), r.fueHoy(), r.mejorRacha(), r.nivel(), alcanzadas, r.siguiente(),
                r.faltasMes(), r.faltasPermitidasMes(), r.diasParaEncender());
    }

    /**
     * El mayor descuento por racha que el socio tiene hoy, o vacío si no alcanzó ninguno. Se
     * aplica en cada renovación mientras mantenga la racha (decisión del gimnasio).
     */
    @Transactional(readOnly = true)
    public Optional<RecompensaRacha> descuentoVigente(UUID socioId) {
        int racha = estado(diasConAsistencia(asistenciaRepository.findBySocioUsuarioIdOrderByFechaHoraDesc(socioId)),
                diasCerrados(), FechaNegocio.hoy()).racha();
        if (racha == 0) return Optional.empty();
        return recompensaRepository.findByActivaTrueOrderByDiasAsc().stream()
                .filter(r -> "DESCUENTO".equals(r.getTipo()) && r.getPorcentaje() != null && r.getDias() <= racha)
                .max(Comparator.comparingInt(RecompensaRacha::getPorcentaje));
    }

    private MiRachaResponse calcular(UUID socioId) {
        Set<LocalDate> dias = diasConAsistencia(asistenciaRepository.findBySocioUsuarioIdOrderByFechaHoraDesc(socioId));
        LocalDate hoy = FechaNegocio.hoy();
        EstadoRacha estado = estado(dias, diasCerrados(), hoy);
        int racha = estado.racha();
        List<RecompensaSocio> recompensas = recompensaRepository.findByActivaTrueOrderByDiasAsc().stream()
                .map(r -> new RecompensaSocio(aRespuesta(r), racha >= r.getDias(), Math.max(0, r.getDias() - racha)))
                .toList();
        RecompensaSocio siguiente = recompensas.stream().filter(r -> !r.alcanzada()).findFirst().orElse(null);
        RecompensaResponse descuento = recompensas.stream()
                .filter(r -> r.alcanzada() && "DESCUENTO".equals(r.recompensa().tipo()) && r.recompensa().porcentaje() != null)
                .map(RecompensaSocio::recompensa)
                .max(Comparator.comparingInt(RecompensaResponse::porcentaje))
                .orElse(null);
        return new MiRachaResponse(racha, dias.contains(hoy), estado.mejor(), nivel(racha), recompensas, siguiente,
                estado.faltasMes(), FALTAS_PERMITIDAS_MES, estado.diasParaEncender(), descuento);
    }

    /**
     * Días (en la hora del gimnasio) con alguna entrada permitida. Una entrada rechazada
     * (sin membresía, suspendido o cuenta desactivada) queda en el historial pero no suma.
     */
    static Set<LocalDate> diasConAsistencia(Collection<Asistencia> asistencias) {
        return asistencias.stream()
                .filter(a -> a.getFechaHora() != null)
                .filter(Asistencia::contabilizable)
                // La entrada guarda la hora del servidor (UTC en Render): el día cuenta en la zona del gimnasio.
                .map(a -> a.getFechaHora().atZone(ZoneId.systemDefault()).withZoneSameInstant(FechaNegocio.zona()).toLocalDate())
                .collect(Collectors.toCollection(TreeSet::new));
    }

    /** Faltas que tolera la racha en un mes: con la tercera, la racha se pierde. */
    static final int FALTAS_PERMITIDAS_MES = 3;

    /** La racha se gana con una semana de ir: hasta el 7.º día de asistencia la llama sigue apagada. */
    static final int DIAS_PARA_ENCENDER = 7;

    /**
     * Estado de la racha.
     *
     * @param racha             días con entrada desde que empezó la racha actual; 0 mientras no llegue a
     *                          {@value #DIAS_PARA_ENCENDER}
     * @param mejor             la racha ganada más larga que ha tenido
     * @param faltasMes         días sin entrada en el mes en curso desde que empezó la racha actual
     * @param diasParaEncender  días de asistencia que le faltan para ganar la racha (0 si ya la tiene)
     */
    record EstadoRacha(int racha, int mejor, int faltasMes, int diasParaEncender) {
    }

    /**
     * Reglas del gimnasio: la racha cuenta los días que el socio entra, se gana al llegar a
     * {@value #DIAS_PARA_ENCENDER} días de asistencia y se pierde con {@value #FALTAS_PERMITIDAS_MES}
     * días sin ir dentro del mismo mes (también mientras la está ganando). Las faltas vuelven a cero
     * al empezar cada mes y al empezar una racha nueva. Hoy no cuenta como falta hasta que termina,
     * y un día en que el gimnasio cerró (lo marca el admin) tampoco es falta.
     */
    static EstadoRacha estado(Set<LocalDate> dias, LocalDate hoy) {
        return estado(dias, Set.of(), hoy);
    }

    static EstadoRacha estado(Set<LocalDate> dias, Set<LocalDate> cerrados, LocalDate hoy) {
        if (dias.isEmpty()) return new EstadoRacha(0, 0, 0, DIAS_PARA_ENCENDER);
        LocalDate primero = new TreeSet<>(dias).first();
        int asistidos = 0;
        int mejor = 0;
        int faltas = 0;
        YearMonth mes = YearMonth.from(primero);
        for (LocalDate dia = primero; !dia.isAfter(hoy); dia = dia.plusDays(1)) {
            if (!YearMonth.from(dia).equals(mes)) {
                mes = YearMonth.from(dia);
                faltas = 0;
            }
            if (dias.contains(dia)) {
                asistidos++;
                if (asistidos >= DIAS_PARA_ENCENDER) mejor = Math.max(mejor, asistidos);
            } else if (!dia.equals(hoy) && asistidos > 0 && !cerrados.contains(dia)) {
                faltas++;
                if (faltas >= FALTAS_PERMITIDAS_MES) {
                    asistidos = 0;
                    faltas = 0;
                }
            }
        }
        boolean ganada = asistidos >= DIAS_PARA_ENCENDER;
        return new EstadoRacha(ganada ? asistidos : 0, mejor, faltas, ganada ? 0 : DIAS_PARA_ENCENDER - asistidos);
    }

    static int racha(Set<LocalDate> dias, LocalDate hoy) {
        return estado(dias, hoy).racha();
    }

    /** Niveles de la llama (como las rachas de TikTok): cambia de tamaño y color a los 15 y 30 días. */
    static String nivel(int racha) {
        if (racha <= 0) return "APAGADA";
        if (racha < 15) return "ENCENDIDA";
        if (racha < 30) return "EPICA";
        return "LEGENDARIA";
    }

    private Set<LocalDate> diasCerrados() {
        return diaCierreRepository.findAllByOrderByFechaAsc().stream()
                .map(DiaCierre::getFecha)
                .collect(Collectors.toSet());
    }

    // ─── Admin ─────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<DiaCierreResponse> diasCierre() {
        return diaCierreRepository.findAllByOrderByFechaAsc().stream().map(RachaService::aRespuesta).toList();
    }

    @Transactional
    public DiaCierreResponse agregarDiaCierre(DiaCierreRequest request) {
        if (request == null || request.fecha() == null) {
            throw new ReglaNegocioException("Elige la fecha en que el gimnasio cierra.");
        }
        String motivo = request.motivo() == null || request.motivo().isBlank() ? null : request.motivo().strip();
        if (motivo != null && motivo.length() > 80) throw new ReglaNegocioException("El motivo admite hasta 80 caracteres.");
        if (diaCierreRepository.existsByFecha(request.fecha())) {
            throw new ReglaNegocioException("Ese día ya está marcado como cerrado.");
        }
        DiaCierre dia = new DiaCierre();
        dia.setFecha(request.fecha());
        dia.setMotivo(motivo);
        return aRespuesta(diaCierreRepository.save(dia));
    }

    @Transactional
    public void quitarDiaCierre(UUID id) {
        DiaCierre dia = diaCierreRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Ese día cerrado no existe."));
        diaCierreRepository.delete(dia);
    }

    static DiaCierreResponse aRespuesta(DiaCierre d) {
        return new DiaCierreResponse(d.getId(), d.getFecha(), d.getMotivo());
    }

    @Transactional(readOnly = true)
    public List<RecompensaResponse> listar() {
        return recompensaRepository.findAllByOrderByDiasAsc().stream().map(RachaService::aRespuesta).toList();
    }

    @Transactional
    public RecompensaResponse crear(RecompensaRequest request) {
        RecompensaRacha r = new RecompensaRacha();
        aplicar(r, request, null);
        return aRespuesta(recompensaRepository.save(r));
    }

    @Transactional
    public RecompensaResponse actualizar(UUID id, RecompensaRequest request) {
        RecompensaRacha r = recompensaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Esa recompensa no existe."));
        aplicar(r, request, id);
        return aRespuesta(recompensaRepository.save(r));
    }

    @Transactional
    public void eliminar(UUID id) {
        RecompensaRacha r = recompensaRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Esa recompensa no existe."));
        recompensaRepository.delete(r);
    }

    private void aplicar(RecompensaRacha r, RecompensaRequest p, UUID id) {
        if (p == null) throw new ReglaNegocioException("Faltan los datos de la recompensa.");
        int dias = p.dias() == null ? 0 : p.dias();
        if (dias < 1 || dias > 365) throw new ReglaNegocioException("Los días de racha van de 1 a 365.");
        String titulo = p.titulo() == null ? "" : p.titulo().strip();
        if (titulo.isEmpty()) throw new ReglaNegocioException("Ponle un título a la recompensa (por ejemplo, 10 % en tu mensualidad).");
        if (titulo.length() > 80) throw new ReglaNegocioException("El título admite hasta 80 caracteres.");
        String descripcion = p.descripcion() == null || p.descripcion().isBlank() ? null : p.descripcion().strip();
        if (descripcion != null && descripcion.length() > 300) throw new ReglaNegocioException("La descripción admite hasta 300 caracteres.");
        String tipo = p.tipo() == null ? "" : p.tipo().strip().toUpperCase(Locale.ROOT);
        if (!TIPOS.contains(tipo)) throw new ReglaNegocioException("El tipo debe ser descuento, premio o mensaje.");
        Integer porcentaje = null;
        if (tipo.equals("DESCUENTO")) {
            if (p.porcentaje() == null || p.porcentaje() < 1 || p.porcentaje() > 100) {
                throw new ReglaNegocioException("Indica el porcentaje del descuento (de 1 a 100).");
            }
            porcentaje = p.porcentaje();
        }
        boolean activa = p.activa() == null || p.activa();
        boolean repetida = id == null ? recompensaRepository.existsByDiasAndActivaTrue(dias)
                : recompensaRepository.existsByDiasAndActivaTrueAndIdNot(dias, id);
        if (activa && repetida) throw new ReglaNegocioException("Ya hay una recompensa activa para " + dias + " días.");
        r.setDias(dias);
        r.setTitulo(titulo);
        r.setDescripcion(descripcion);
        r.setTipo(tipo);
        r.setPorcentaje(porcentaje);
        r.setActiva(activa);
    }

    static RecompensaResponse aRespuesta(RecompensaRacha r) {
        return new RecompensaResponse(r.getId(), r.getDias(), r.getTitulo(), r.getDescripcion(), r.getTipo(), r.getPorcentaje(),
                Boolean.TRUE.equals(r.getActiva()));
    }
}
