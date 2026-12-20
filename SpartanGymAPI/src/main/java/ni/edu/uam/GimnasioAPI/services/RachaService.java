package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.MiRachaResponse;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RachaRecepcion;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RecompensaRequest;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RecompensaResponse;
import ni.edu.uam.GimnasioAPI.dto.RachaDtos.RecompensaSocio;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.models.RecompensaRacha;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.AsistenciaRepository;
import ni.edu.uam.GimnasioAPI.repositories.RecompensaRachaRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Racha de asistencia: días seguidos con al menos una entrada permitida al gimnasio. Se calcula con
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
        return new RachaRecepcion(r.racha(), r.fueHoy(), r.mejorRacha(), r.nivel(), alcanzadas, r.siguiente());
    }

    private MiRachaResponse calcular(UUID socioId) {
        Set<LocalDate> dias = diasConAsistencia(asistenciaRepository.findBySocioUsuarioIdOrderByFechaHoraDesc(socioId));
        LocalDate hoy = FechaNegocio.hoy();
        int racha = racha(dias, hoy);
        List<RecompensaSocio> recompensas = recompensaRepository.findByActivaTrueOrderByDiasAsc().stream()
                .map(r -> new RecompensaSocio(aRespuesta(r), racha >= r.getDias(), Math.max(0, r.getDias() - racha)))
                .toList();
        RecompensaSocio siguiente = recompensas.stream().filter(r -> !r.alcanzada()).findFirst().orElse(null);
        return new MiRachaResponse(racha, dias.contains(hoy), mejorRacha(dias), nivel(racha), recompensas, siguiente);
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

    /** Días seguidos hasta hoy; si hoy aún no entró, hasta ayer (la racha no se pierde hasta mañana). */
    static int racha(Set<LocalDate> dias, LocalDate hoy) {
        LocalDate dia = dias.contains(hoy) ? hoy : hoy.minusDays(1);
        int racha = 0;
        while (dias.contains(dia)) {
            racha++;
            dia = dia.minusDays(1);
        }
        return racha;
    }

    static int mejorRacha(Set<LocalDate> dias) {
        int mejor = 0;
        int actual = 0;
        LocalDate previo = null;
        for (LocalDate d : new TreeSet<>(dias)) {
            actual = previo != null && previo.plusDays(1).equals(d) ? actual + 1 : 1;
            mejor = Math.max(mejor, actual);
            previo = d;
        }
        return mejor;
    }

    /** Niveles de la llama (como las rachas de TikTok): cambia de tamaño y color a los 15 y 30 días. */
    static String nivel(int racha) {
        if (racha <= 0) return "APAGADA";
        if (racha < 15) return "ENCENDIDA";
        if (racha < 30) return "EPICA";
        return "LEGENDARIA";
    }

    // ─── Admin ─────────────────────────────────────────────────────────────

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
