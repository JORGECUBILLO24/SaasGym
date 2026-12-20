package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.DiaEspecialRequest;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.DiaHorario;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.HorarioGeneralRequest;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.HorarioGeneralResponse;
import ni.edu.uam.GimnasioAPI.dto.HorarioDtos.HorarioResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.DiaEspecial;
import ni.edu.uam.GimnasioAPI.models.HorarioGeneral;
import ni.edu.uam.GimnasioAPI.repositories.DiaEspecialRepository;
import ni.edu.uam.GimnasioAPI.repositories.HorarioGeneralRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.HorarioSucursal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Horario del gimnasio. El admin arma uno general (días de la semana, horas y meses en que rige)
 * y después ajusta días sueltos del calendario: cerrado, otro horario o una nota. El socio lo ve en
 * la app y la racha no cuenta como falta un día en que el gimnasio no abrió.
 *
 * <p>Todas las consultas filtran por el gimnasio de la sesión a mano: el superadmin tiene acceso
 * raíz y Hibernate no le filtra por gimnasio.
 */
@Service
@RequiredArgsConstructor
public class HorarioService {

    public static final String ABIERTO = "ABIERTO";
    public static final String CERRADO = "CERRADO";
    public static final String SIN_HORARIO = "SIN_HORARIO";

    /** Rango máximo que se puede pedir de una vez (un año y un poco, para el calendario). */
    static final int MAX_DIAS_RANGO = 400;
    static final int MAX_MESES = 60;

    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter H12 = DateTimeFormatter.ofPattern("hh:mm a", Locale.US);

    private final HorarioGeneralRepository generalRepository;
    private final DiaEspecialRepository especialRepository;

    // ─── Lectura (socio, recepción y admin) ────────────────────────────────

    @Transactional(readOnly = true)
    public HorarioResponse horario(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null) throw new ReglaNegocioException("Indica desde y hasta qué fecha.");
        if (hasta.isBefore(desde)) throw new ReglaNegocioException("La fecha final no puede ser antes de la inicial.");
        if (ChronoUnit.DAYS.between(desde, hasta) > MAX_DIAS_RANGO) {
            throw new ReglaNegocioException("Pide como máximo " + MAX_DIAS_RANGO + " días de horario a la vez.");
        }
        Optional<HorarioGeneral> general = generalRepository.findByGimnasioId(gimnasio());
        Map<LocalDate, DiaEspecial> especiales = especiales(desde, hasta);
        List<DiaHorario> dias = new ArrayList<>();
        for (LocalDate dia = desde; !dia.isAfter(hasta); dia = dia.plusDays(1)) {
            dias.add(resolver(dia, general.orElse(null), especiales.get(dia)));
        }
        return new HorarioResponse(general.map(HorarioService::aRespuesta).orElse(null), dias);
    }

    /**
     * Días del rango en que el gimnasio no abrió: cerrados a propósito o fuera de los días del
     * horario general. La racha no los cuenta como falta.
     */
    @Transactional(readOnly = true)
    public Set<LocalDate> diasCerrados(LocalDate desde, LocalDate hasta) {
        if (desde == null || hasta == null || hasta.isBefore(desde)) return Set.of();
        HorarioGeneral general = generalRepository.findByGimnasioId(gimnasio()).orElse(null);
        Map<LocalDate, DiaEspecial> especiales = especiales(desde, hasta);
        Set<LocalDate> cerrados = new HashSet<>();
        for (LocalDate dia = desde; !dia.isAfter(hasta); dia = dia.plusDays(1)) {
            if (CERRADO.equals(resolver(dia, general, especiales.get(dia)).estado())) cerrados.add(dia);
        }
        return cerrados;
    }

    /** Cómo queda un día: el día especial manda; si no hay, el horario general si rige ese mes. */
    static DiaHorario resolver(LocalDate dia, HorarioGeneral general, DiaEspecial especial) {
        boolean rige = general != null && Arrays.asList(general.getMeses().split(",")).contains(YearMonth.from(dia).toString());
        boolean abreEseDia = rige && Arrays.asList(general.getDiasSemana().split(","))
                .contains(HorarioSucursal.DIAS.get(dia.getDayOfWeek().getValue() - 1));
        if (especial != null) {
            if (especial.isCerrado()) return new DiaHorario(dia, CERRADO, null, null, especial.getNota(), true);
            if (especial.getHoraApertura() != null) {
                return new DiaHorario(dia, ABIERTO, texto(especial.getHoraApertura()), texto(especial.getHoraCierre()), especial.getNota(), true);
            }
            // Solo una nota: el día sigue lo que diga el horario general.
            if (abreEseDia) return new DiaHorario(dia, ABIERTO, texto(general.getHoraApertura()), texto(general.getHoraCierre()), especial.getNota(), true);
            return new DiaHorario(dia, rige ? CERRADO : SIN_HORARIO, null, null, especial.getNota(), true);
        }
        if (abreEseDia) return new DiaHorario(dia, ABIERTO, texto(general.getHoraApertura()), texto(general.getHoraCierre()), null, false);
        return new DiaHorario(dia, rige ? CERRADO : SIN_HORARIO, null, null, null, false);
    }

    // ─── Admin ─────────────────────────────────────────────────────────────

    @Transactional
    public HorarioGeneralResponse guardarGeneral(HorarioGeneralRequest request) {
        if (request == null) throw new ReglaNegocioException("Falta el horario.");
        String dias = HorarioSucursal.dias(request.diasSemana() == null ? List.of() : request.diasSemana());
        LocalTime apertura = hora(request.apertura(), "hora de apertura");
        LocalTime cierre = hora(request.cierre(), "hora de cierre");
        exigirOrden(apertura, cierre);
        String meses = meses(request.meses());

        HorarioGeneral general = generalRepository.findByGimnasioId(gimnasio()).orElseGet(HorarioGeneral::new);
        general.setDiasSemana(dias);
        general.setHoraApertura(apertura);
        general.setHoraCierre(cierre);
        general.setMeses(meses);
        general.setActualizadoEn(LocalDateTime.now());
        return aRespuesta(generalRepository.save(general));
    }

    @Transactional
    public DiaHorario guardarDia(LocalDate fecha, DiaEspecialRequest request) {
        if (fecha == null) throw new ReglaNegocioException("Elige el día.");
        if (request == null) throw new ReglaNegocioException("Falta lo que cambia ese día.");
        boolean cerrado = Boolean.TRUE.equals(request.cerrado());
        String nota = request.nota() == null || request.nota().isBlank() ? null : request.nota().strip();
        if (nota != null && nota.length() > 200) throw new ReglaNegocioException("La nota admite hasta 200 caracteres.");
        boolean conHoras = !cerrado && (!vacio(request.apertura()) || !vacio(request.cierre()));
        LocalTime apertura = null;
        LocalTime cierre = null;
        if (conHoras) {
            apertura = hora(request.apertura(), "hora de apertura");
            cierre = hora(request.cierre(), "hora de cierre");
            exigirOrden(apertura, cierre);
        }
        if (!cerrado && !conHoras && nota == null) {
            throw new ReglaNegocioException("Marca el día cerrado, ponle un horario especial o escribe una nota.");
        }

        DiaEspecial dia = especialRepository.findByGimnasioIdAndFecha(gimnasio(), fecha).orElseGet(DiaEspecial::new);
        dia.setFecha(fecha);
        dia.setCerrado(cerrado);
        dia.setHoraApertura(apertura);
        dia.setHoraCierre(cierre);
        dia.setNota(nota);
        DiaEspecial guardado = especialRepository.save(dia);
        return resolver(fecha, generalRepository.findByGimnasioId(gimnasio()).orElse(null), guardado);
    }

    /** Quita lo especial de ese día: vuelve al horario general. */
    @Transactional
    public void quitarDia(LocalDate fecha) {
        especialRepository.findByGimnasioIdAndFecha(gimnasio(), fecha).ifPresent(especialRepository::delete);
    }

    // ─── Apoyo ─────────────────────────────────────────────────────────────

    private Map<LocalDate, DiaEspecial> especiales(LocalDate desde, LocalDate hasta) {
        return especialRepository.findByGimnasioIdAndFechaBetweenOrderByFechaAsc(gimnasio(), desde, hasta).stream()
                .collect(Collectors.toMap(DiaEspecial::getFecha, Function.identity(), (a, b) -> a));
    }

    private static UUID gimnasio() {
        return TenantContext.gimnasioActual();
    }

    /** «21:00», «9:00 PM» o «09:00 pm» → 21:00. */
    static LocalTime hora(String valor, String campo) {
        if (vacio(valor)) throw new ReglaNegocioException("Elige la " + campo + ".");
        String limpio = valor.strip();
        try {
            return LocalTime.parse(limpio.length() == 4 ? "0" + limpio : limpio, HH_MM);
        } catch (DateTimeParseException e24) {
            try {
                return LocalTime.parse(HorarioSucursal.hora(limpio, campo), H12);
            } catch (DateTimeParseException e12) {
                throw new ReglaNegocioException("Elige la " + campo + " con el selector de hora.");
            }
        }
    }

    private static void exigirOrden(LocalTime apertura, LocalTime cierre) {
        if (!cierre.isAfter(apertura)) throw new ReglaNegocioException("La hora de cierre tiene que ser después de la de apertura.");
    }

    /** «2027-01», «2026-12» → «2026-12,2027-01», sin repetir. */
    static String meses(List<String> meses) {
        if (meses == null || meses.isEmpty()) throw new ReglaNegocioException("Elige al menos un mes en que rige el horario.");
        if (meses.size() > MAX_MESES) throw new ReglaNegocioException("Elige como máximo " + MAX_MESES + " meses.");
        TreeSet<YearMonth> ordenados = new TreeSet<>();
        for (String mes : meses) {
            try {
                ordenados.add(YearMonth.parse(mes == null ? "" : mes.strip()));
            } catch (DateTimeParseException e) {
                throw new ReglaNegocioException("Mes no válido: " + mes);
            }
        }
        return ordenados.stream().map(YearMonth::toString).collect(Collectors.joining(","));
    }

    private static boolean vacio(String s) {
        return s == null || s.isBlank();
    }

    private static String texto(LocalTime hora) {
        return hora == null ? null : hora.format(HH_MM);
    }

    static HorarioGeneralResponse aRespuesta(HorarioGeneral g) {
        return new HorarioGeneralResponse(List.of(g.getDiasSemana().split(",")), texto(g.getHoraApertura()),
                texto(g.getHoraCierre()), List.of(g.getMeses().split(",")));
    }
}
