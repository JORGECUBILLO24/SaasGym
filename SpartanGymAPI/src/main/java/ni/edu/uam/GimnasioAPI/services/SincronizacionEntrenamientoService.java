package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.EstadoSerie;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.ResultadoSerie;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SerieGuardada;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SerieRequest;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SesionGuardada;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SesionRequest;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SincronizarRequest;
import ni.edu.uam.GimnasioAPI.dto.EntrenamientoDtos.SincronizarResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.exceptions.SesionDeOtroSocioException;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.EscrituraEntrenamientoRepository;
import ni.edu.uam.GimnasioAPI.repositories.EscrituraEntrenamientoRepository.SesionPropia;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.RelojCelular;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Sube las series que el celular guardó. Tiene que poder repetirse: el celular reintenta cuando
 * se corta la respuesta, y dos celulares pueden enviar a la vez. Una serie mala no frena a las
 * demás, así que los rechazos van por serie y no como error del envío.
 */
@Service
@RequiredArgsConstructor
public class SincronizacionEntrenamientoService {

    static final int MAXIMO_SERIES = 200;
    private static final String VALIDACION = "VALIDACION";
    private static final String ID_NO_DISPONIBLE = "ID_NO_DISPONIBLE";

    private final SocioDeSesion socioDeSesion;
    private final EscrituraEntrenamientoRepository escritura;

    /** Una serie del envío, con el lugar que ocupa para responder en el mismo orden. */
    private record Enviada(int posicion, SesionRequest sesion, SerieRequest serie) {
        UUID id() {
            return serie.id();
        }
    }

    /** Un ejercicio de una rutina en un día: lo mismo que identifica a un completado. */
    private record PorCompletar(UUID rutinaId, Long ejercicioId, LocalDate fecha) {
    }

    @Transactional
    public SincronizarResponse sincronizar(SincronizarRequest request, Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        List<Enviada> enviadas = leer(request, socio);
        ResultadoSerie[] resultados = new ResultadoSerie[enviadas.size()];
        Instant ahora = FechaNegocio.instante();
        RelojCelular reloj = RelojCelular.de(request.enviadoEn(), ahora);

        escritura.bloquearEnviosDe(socio);
        List<Enviada> validas = separarInvalidas(enviadas, resultados);

        // Siempre en orden de id: dos envíos que comparten ids se esperan, pero no se traban entre sí.
        Map<UUID, SesionRequest> porCrear = new TreeMap<>();
        validas.forEach(enviada -> porCrear.putIfAbsent(enviada.sesion().id(), enviada.sesion()));
        Set<UUID> creadas = new HashSet<>();
        Map<UUID, SesionPropia> sesiones = new LinkedHashMap<>();
        for (SesionRequest sesion : porCrear.values()) {
            Instant iniciada = reloj.corregir(sesion.iniciadaEn());
            LocalDate fecha = LocalDate.ofInstant(iniciada, FechaNegocio.zona());
            if (escritura.crearSesion(socio, sesion.id(), sesion.rutinaId(), iniciada, fecha, ahora)) {
                creadas.add(sesion.id());
            }
            escritura.buscarSesion(socio, sesion.id()).ifPresent(propia -> sesiones.put(propia.id(), propia));
        }

        validas.sort(Comparator.comparing(Enviada::id).thenComparing(enviada -> enviada.serie().revision()));
        Map<PorCompletar, Set<UUID>> nuevas = new LinkedHashMap<>();
        for (Enviada enviada : validas) {
            SesionPropia sesion = sesiones.get(enviada.sesion().id());
            if (sesion == null) {
                resultados[enviada.posicion()] = idNoDisponible(enviada.id(),
                        "El identificador de la sesión no está disponible. Genera otro para la sesión.");
                continue;
            }
            SerieGuardada serie = corregida(enviada.serie(), reloj);
            Optional<Boolean> guardada = escritura.guardarSerie(socio, sesion.id(), serie, ahora);
            resultados[enviada.posicion()] = guardada.isPresent()
                    ? ResultadoSerie.de(serie.id(), EstadoSerie.GUARDADA)
                    : porQueNoSeGuardo(socio, serie);
            if (guardada.orElse(false) && sesion.rutinaId() != null) {
                nuevas.computeIfAbsent(new PorCompletar(sesion.rutinaId(), serie.ejercicioId(), sesion.fecha()),
                        clave -> new HashSet<>()).add(serie.id());
            }
        }
        nuevas.forEach((clave, ids) ->
                escritura.marcarSiSeCompleto(socio, clave.rutinaId(), clave.ejercicioId(), clave.fecha(), ids));

        for (UUID creada : creadas) {
            if (escritura.borrarSesionSiEstaVacia(socio, creada)) {
                sesiones.remove(creada);
            }
        }
        return new SincronizarResponse(enElOrdenDelEnvio(request, sesiones), List.of(resultados));
    }

    /** Revisa el envío completo. Lo que falle aquí es un error de la app, no de una serie. */
    private List<Enviada> leer(SincronizarRequest request, Socio socio) {
        if (request.socioId() == null) {
            throw new ReglaNegocioException("Falta indicar de quién son las series.");
        }
        if (!request.socioId().equals(socio.getUsuarioId())) {
            throw new SesionDeOtroSocioException();
        }
        if (!RelojCelular.esValido(request.enviadoEn())) {
            throw new ReglaNegocioException("Falta la hora de envío o no es válida.");
        }
        if (request.sesiones() == null) {
            throw new ReglaNegocioException("Faltan las sesiones.");
        }
        List<Enviada> enviadas = new ArrayList<>();
        for (SesionRequest sesion : request.sesiones()) {
            if (sesion == null || sesion.id() == null) {
                throw new ReglaNegocioException("Hay una sesión sin identificador.");
            }
            for (SerieRequest serie : Objects.requireNonNullElse(sesion.series(), List.<SerieRequest>of())) {
                if (serie == null || serie.id() == null) {
                    throw new ReglaNegocioException("Hay una serie sin identificador.");
                }
                enviadas.add(new Enviada(enviadas.size(), sesion, serie));
            }
        }
        if (enviadas.size() > MAXIMO_SERIES) {
            throw new ReglaNegocioException("Se pueden subir hasta " + MAXIMO_SERIES + " series por envío.");
        }
        return enviadas;
    }

    private List<Enviada> separarInvalidas(List<Enviada> enviadas, ResultadoSerie[] resultados) {
        Set<Long> ejercicios = escritura.ejerciciosQueExisten(enviadas.stream()
                .map(enviada -> enviada.serie().ejercicioId()).filter(Objects::nonNull).collect(Collectors.toSet()));
        List<Enviada> validas = new ArrayList<>();
        for (Enviada enviada : enviadas) {
            Optional<String> problema = ReglasSerie.problema(enviada.serie());
            if (problema.isEmpty() && !ejercicios.contains(enviada.serie().ejercicioId())) {
                problema = Optional.of("Ese ejercicio no existe.");
            }
            if (problema.isEmpty() && !RelojCelular.esValido(enviada.sesion().iniciadaEn())) {
                problema = Optional.of("La sesión no trae una hora de inicio válida.");
            }
            if (problema.isPresent()) {
                resultados[enviada.posicion()] = ResultadoSerie.rechazada(enviada.id(), VALIDACION, problema.get());
            } else {
                validas.add(enviada);
            }
        }
        return validas;
    }

    private static SerieGuardada corregida(SerieRequest serie, RelojCelular reloj) {
        return new SerieGuardada(serie.id(), serie.ejercicioId(), serie.numero(),
                ReglasSerie.redondear(serie.pesoKg()), serie.repeticiones(), reloj.corregir(serie.realizadaEn()),
                serie.revision(), Boolean.TRUE.equals(serie.eliminada()));
    }

    private ResultadoSerie porQueNoSeGuardo(Socio socio, SerieGuardada nueva) {
        SerieGuardada actual = escritura.buscarSerie(socio, nueva.id()).orElse(null);
        if (actual == null) {
            return idNoDisponible(nueva.id(), "Ese identificador no está disponible. Genera otro para la serie.");
        }
        if (!actual.ejercicioId().equals(nueva.ejercicioId())) {
            return ResultadoSerie.rechazada(nueva.id(), VALIDACION, "Esta serie ya está anotada en otro ejercicio.");
        }
        return esLaMisma(actual, nueva)
                ? ResultadoSerie.de(nueva.id(), EstadoSerie.YA_ESTABA)
                : ResultadoSerie.desactualizada(actual);
    }

    /** No compara la hora: al reintentar, la corrección del reloj puede dar otra. */
    private static boolean esLaMisma(SerieGuardada actual, SerieGuardada enviada) {
        if (actual.revision() != enviada.revision() || actual.eliminada() != enviada.eliminada()) {
            return false;
        }
        return actual.eliminada() || (actual.numero() == enviada.numero()
                && actual.repeticiones() == enviada.repeticiones()
                && actual.pesoKg().compareTo(enviada.pesoKg()) == 0);
    }

    /** No dice de quién es ni qué tiene: solo que la app debe generar otro id. */
    private static ResultadoSerie idNoDisponible(UUID id, String mensaje) {
        return ResultadoSerie.rechazada(id, ID_NO_DISPONIBLE, mensaje);
    }

    private static List<SesionGuardada> enElOrdenDelEnvio(SincronizarRequest request, Map<UUID, SesionPropia> sesiones) {
        return request.sesiones().stream().map(SesionRequest::id).distinct()
                .map(sesiones::get).filter(Objects::nonNull)
                .map(sesion -> new SesionGuardada(sesion.id(), sesion.fecha()))
                .toList();
    }
}
