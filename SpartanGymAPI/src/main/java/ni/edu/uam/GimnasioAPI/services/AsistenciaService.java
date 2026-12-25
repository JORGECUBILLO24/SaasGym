package ni.edu.uam.GimnasioAPI.services;

import jakarta.annotation.PostConstruct;
import ni.edu.uam.GimnasioAPI.exceptions.*;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.AsistenciaQrRequest;
import ni.edu.uam.GimnasioAPI.dto.AsistenciaQrTokenResponse;
import ni.edu.uam.GimnasioAPI.dto.AsistenciaQrValidationResponse;
import ni.edu.uam.GimnasioAPI.dto.AsistenciaRequest;
import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.AsistenciaRepository;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.springframework.core.env.Environment;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

@Service
@RequiredArgsConstructor
public class AsistenciaService {

    private static final String QR_SOCIO_PREFIX = "GIMNASIO_ASISTENCIA";
    private static final String QR_WEB_PREFIX = "GIMNASIO_VALIDACION_WEB";
    private static final long QR_TTL_SECONDS = 180;
    private static final long MARGEN_CONSULTA_QR_SEGUNDOS = 60;
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("h:mm a", Locale.US);
    private static final int LARGO_MINIMO_SECRETO = 32;
    // Solo se usa en el perfil "local". Fuera de ese perfil, app.qr.secret es obligatorio.
    private static final String SECRETO_DESARROLLO = "secreto-qr-solo-para-desarrollo-local-no-usar-en-produccion";

    private final AsistenciaRepository asistenciaRepository;
    private final SocioRepository socioRepository;
    private final UsuarioRepository usuarioRepository;
    private final MembresiaSocioRepository membresiaSocioRepository;
    private final QrWebSessionStore sesionesQrWeb;
    private final Environment environment;
    private final AlcanceSucursal alcanceSucursal;

    @Value("${app.qr.secret:}")
    private String qrSecret;

    // Falla el arranque si falta ATTENDANCE_QR_SECRET fuera del perfil local, en vez de firmar
    // los QR con un valor fijo que cualquiera puede leer en el repositorio y usar para fabricar QR.
    @PostConstruct
    void validarSecreto() {
        boolean local = Arrays.asList(environment.getActiveProfiles()).contains("local");
        if (qrSecret == null || qrSecret.isBlank()) {
            if (local) {
                qrSecret = SECRETO_DESARROLLO;
                return;
            }
            throw new IllegalStateException(
                    "app.qr.secret no esta configurado (variable de entorno ATTENDANCE_QR_SECRET). "
                            + "Es obligatoria fuera del perfil 'local'.");
        }
        if (!local && qrSecret.length() < LARGO_MINIMO_SECRETO) {
            throw new IllegalStateException(
                    "ATTENDANCE_QR_SECRET es demasiado debil: debe tener al menos " + LARGO_MINIMO_SECRETO
                            + " caracteres.");
        }
    }

    @Transactional
    public Asistencia registrarEntrada(AsistenciaRequest request) {
        return registrarAsistencia(buscarSocio(request), null).asistencia();
    }

    private Socio buscarSocio(AsistenciaRequest request) {
        if (request.getIdSocio() == null) {
            throw new ReglaNegocioException("Indica qué socio está entrando.");
        }
        return socioRepository.findById(request.getIdSocio())
                .orElseThrow(() -> new RecursoNoEncontradoException("Error: Socio no encontrado."));
    }

    /** Check-in manual: registra la entrada y devuelve la decision de acceso para mostrarla. */
    @Transactional
    public ni.edu.uam.GimnasioAPI.dto.AsistenciaResponse registrarEntradaConDecision(AsistenciaRequest request) {
        Entrada entrada = registrarAsistencia(buscarSocio(request), null);
        Asistencia asistencia = entrada.asistencia();
        DecisionAcceso decision = decidirAcceso(asistencia.getSocio());
        ni.edu.uam.GimnasioAPI.dto.AsistenciaResponse respuesta = ni.edu.uam.GimnasioAPI.dto.AsistenciaResponse.desde(asistencia);
        respuesta.setEstado(decision.estado());
        respuesta.setMensaje(mensaje(entrada, decision));
        respuesta.setReingreso(entrada.reingreso());
        return respuesta;
    }

    public AsistenciaQrTokenResponse generarQrAsistencia(String emailUsuario) {
        Usuario usuario = buscarUsuarioAutenticado(emailUsuario);
        Socio socio = socioRepository.findById(usuario.getId())
                .orElseThrow(() -> new AccesoDenegadoException("El usuario autenticado no tiene perfil de socio."));
        Instant generado = Instant.now();
        Instant expira = generado.plusSeconds(QR_TTL_SECONDS);
        String nonce = UUID.randomUUID().toString();
        String datos = socio.getUsuarioId() + "|" + nonce + "|" + expira.getEpochSecond();
        String firma = firmar(datos);
        String token = QR_SOCIO_PREFIX + "|" + datos + "|" + firma;

        return AsistenciaQrTokenResponse.builder()
                .token(token)
                .socioId(socio.getUsuarioId())
                .socio(socio.getNombres() + " " + socio.getApellidos())
                .generadoEn(LocalDateTime.ofInstant(generado, ZoneId.systemDefault()))
                .expiraEn(LocalDateTime.ofInstant(expira, ZoneId.systemDefault()))
                .ttlSegundos(QR_TTL_SECONDS)
                .build();
    }

    public AsistenciaQrTokenResponse generarQrValidacionWeb(String emailUsuario) {
        Usuario creador = buscarUsuarioAutenticado(emailUsuario);

        Instant generado = Instant.now();
        Instant expira = generado.plusSeconds(QR_TTL_SECONDS);
        UUID sessionId = UUID.randomUUID();
        String nonce = UUID.randomUUID().toString();
        String datos = sessionId + "|" + nonce + "|" + expira.getEpochSecond();
        String firma = firmar(datos);
        String token = QR_WEB_PREFIX + "|" + datos + "|" + firma;
        String tokenHash = hashToken(token);
        sesionesQrWeb.guardar(sessionId, tokenHash, expira, creador.getId() != null ? creador.getId().toString() : null);

        return AsistenciaQrTokenResponse.builder()
                .token(token)
                .sessionId(sessionId)
                .generadoEn(LocalDateTime.ofInstant(generado, ZoneId.systemDefault()))
                .expiraEn(LocalDateTime.ofInstant(expira, ZoneId.systemDefault()))
                .ttlSegundos(QR_TTL_SECONDS)
                .build();
    }

    @Transactional
    public AsistenciaQrValidationResponse registrarEntradaQr(AsistenciaQrRequest request, String emailUsuario) {
        Usuario actor = buscarUsuarioAutenticado(emailUsuario);

        QrSocioPayload payload = validarTokenQrSocio(request != null ? request.getToken() : null);

        if (qrGastado(payload.tokenHash())) {
            throw new ConflictoException("QR ya utilizado. Solicita al socio generar uno nuevo.");
        }

        Socio socio = socioRepository.findById(payload.socioId())
                .orElseThrow(() -> new ReglaNegocioException("QR inválido: socio no encontrado."));
        if (!alcanceSucursal.alcanzaSocio(actor, socio)) {
            throw new AccesoDenegadoException("Ese socio pertenece a otra sucursal");
        }

        try {
            return construirRespuestaValidacion(registrarAsistencia(socio, payload.tokenHash()), null);
        } catch (DataIntegrityViolationException e) {
            throw new ConflictoException("QR ya utilizado. Solicita al socio generar uno nuevo.");
        }
    }

    /**
     * Lo que decide una puerta con el código que el socio muestra en su app. Un código que no vale no es un
     * error de la puerta: se responde que no se abre y por qué.
     *
     * @param sucursalId la de la puerta; null si deja pasar a socios de cualquiera
     */
    @Transactional
    public EntradaPorPuerta entrarPorPuerta(String token, UUID sucursalId) {
        QrSocioPayload payload;
        try {
            payload = validarTokenQrSocio(token == null ? null : token.strip());
        } catch (ReglaNegocioException e) {
            return new EntradaPorPuerta(false, "Codigo", e.getMessage(), null);
        }
        Socio socio = socioRepository.findById(payload.socioId()).orElse(null);
        if (socio == null) {
            return new EntradaPorPuerta(false, "Codigo", "Ese código no es de este gimnasio.", null);
        }
        // Antes de mirar si ya se usó: dos lectores con el mismo código a la vez abren una sola vez.
        asistenciaRepository.bloquearSocio(socio.getUsuarioId());
        if (qrGastado(payload.tokenHash())) {
            return new EntradaPorPuerta(false, "Codigo", "Ese código ya se usó. Genera otro en la app.", null);
        }
        if (sucursalId != null && socio.getSucursal() != null && !sucursalId.equals(socio.getSucursal().getId())) {
            return new EntradaPorPuerta(false, "Otra sucursal", "Tu membresía es de la sucursal " + socio.getSucursal().getNombre() + ".", null);
        }
        Entrada entrada = registrarAsistencia(socio, payload.tokenHash());
        DecisionAcceso decision = decidirAcceso(socio);
        return new EntradaPorPuerta(decision.permitido(), decision.estado(),
                decision.permitido() ? "Bienvenido, " + socio.getNombres() + "." : "Pasa por recepción para revisar tu membresía.",
                entrada.asistencia().getId());
    }

    /** @param entrada null si no quedó anotado ningún intento */
    public record EntradaPorPuerta(boolean abrir, String estado, String mensaje, UUID entrada) {
    }

    @Transactional
    public AsistenciaQrValidationResponse registrarEntradaQrWeb(AsistenciaQrRequest request, String emailUsuario) {
        Usuario usuario = buscarUsuarioAutenticado(emailUsuario);
        Socio socio = socioRepository.findById(usuario.getId())
                .orElseThrow(() -> new AccesoDenegadoException("El usuario autenticado no tiene perfil de socio."));
        QrWebPayload payload = validarTokenQrWeb(request != null ? request.getToken() : null, true);
        QrWebSessionStore.Session sesion = buscarSesionQrWeb(payload.sessionId());

        if (!sesion.tokenHash().equals(payload.tokenHash())) {
            throw new ReglaNegocioException("QR inválido: sesión no coincide con el token.");
        }

        exigirMismoGimnasio(sesion);

        if (qrGastado(payload.tokenHash())) {
            throw new ConflictoException("QR ya utilizado. Solicita a recepción que genere uno nuevo.");
        }

        try {
            return construirRespuestaValidacion(registrarAsistencia(socio, payload.tokenHash()), payload.sessionId());
        } catch (DataIntegrityViolationException e) {
            throw new ConflictoException("QR ya utilizado. Solicita a recepción que genere uno nuevo.");
        }
    }

    public AsistenciaQrValidationResponse consultarEstadoQrValidacion(AsistenciaQrRequest request, String emailUsuario) {
        QrWebPayload payload = validarTokenQrWeb(request != null ? request.getToken() : null, false);
        // Pasado un margen corto tras el vencimiento, el QR ya no revela a quien lo uso: una foto
        // del QR de recepcion no sirve para consultar despues los datos del socio que entro.
        if (Instant.now().getEpochSecond() > payload.expiraEpoch() + MARGEN_CONSULTA_QR_SEGUNDOS) {
            return AsistenciaQrValidationResponse.builder()
                    .sessionId(payload.sessionId())
                    .estado("Expirado")
                    .mensaje("QR expirado. Genera uno nuevo.")
                    .build();
        }
        QrWebSessionStore.Session sesion = sesionesQrWeb.buscar(payload.sessionId()).orElse(null);
        // Sin sesion no hay forma de saber quien genero el QR: el token solo no revela al socio.
        if (sesion == null) {
            return sesionNoEncontrada(payload.sessionId());
        }
        if (!sesion.tokenHash().equals(payload.tokenHash())) {
            throw new ReglaNegocioException("QR inválido: sesión no coincide con el token.");
        }
        exigirCreador(sesion, emailUsuario);

        return consultarEstadoQrValidacion(payload.sessionId(), payload.tokenHash(), payload.expirado());
    }

    public AsistenciaQrValidationResponse consultarEstadoQrValidacion(UUID sessionId, String emailUsuario) {

        QrWebSessionStore.Session sesion = sesionesQrWeb.buscar(sessionId).orElse(null);
        if (sesion == null) {
            return sesionNoEncontrada(sessionId);
        }
        exigirCreador(sesion, emailUsuario);

        return consultarEstadoQrValidacion(sessionId, sesion.tokenHash(), sesion.expirado());
    }

    private static AsistenciaQrValidationResponse sesionNoEncontrada(UUID sessionId) {
        return AsistenciaQrValidationResponse.builder()
                .sessionId(sessionId)
                .estado("Expirado")
                .mensaje("QR expirado o sesión no encontrada. Genera uno nuevo.")
                .build();
    }

    /** Los usuarios se buscan dentro del gimnasio de la sesión: si quien generó el QR no aparece, es de otro. */
    private void exigirMismoGimnasio(QrWebSessionStore.Session sesion) {
        if (sesion.creador() != null && !usuarioRepository.existsById(UUID.fromString(sesion.creador()))) {
            throw new ReglaNegocioException("QR inválido para este gimnasio.");
        }
    }

    /**
     * Solo quien mostro el QR en recepcion ve quien lo escaneo: otra persona del personal con el
     * token o el id de sesion (una foto de la pantalla, el historial) no obtiene datos del socio.
     */
    private void exigirCreador(QrWebSessionStore.Session sesion, String emailUsuario) {
        if (sesion.creador() == null) {
            return; // sesiones guardadas antes de registrar al creador; vencen en minutos
        }
        Usuario consultante = buscarUsuarioAutenticado(emailUsuario);
        if (!sesion.creador().equals(consultante.getId().toString())) {
            throw new AccesoDenegadoException("Este QR lo generó otra persona; genera uno propio.");
        }
    }

    public List<Asistencia> obtenerHistorial(UUID socioId) {
        return asistenciaRepository.findBySocioUsuarioIdOrderByFechaHoraDesc(socioId);
    }

    private Usuario buscarUsuarioAutenticado(String emailUsuario) {
        return usuarioRepository.findByEmailIgnoreCase(emailUsuario)
                .orElseThrow(() -> new NoAutenticadoException("Usuario autenticado no encontrado."));
    }

    /** @param reingreso ya había entrado hoy: es la misma entrada de antes, no una nueva */
    private record Entrada(Asistencia asistencia, boolean reingreso) {
    }

    private boolean qrGastado(String tokenHash) {
        return asistenciaRepository.existsByQrTokenHash(tokenHash) || asistenciaRepository.existeReingreso(tokenHash);
    }

    /**
     * Un día es una sola asistencia, entre las veces que entre: quien ya entró hoy y sigue teniendo acceso
     * vuelve a pasar sin que se le cuente otra. El acceso se decide de nuevo cada vez: si en el medio lo
     * suspendieron o se le venció la membresía, no pasa, y ese intento sí queda aparte.
     *
     * <p>No se bloquea el registro por falta de acceso: recepción ve en pantalla la decisión.
     */
    private Entrada registrarAsistencia(Socio socio, String qrTokenHash) {
        asistenciaRepository.bloquearSocio(socio.getUsuarioId());
        // Se guarda la decisión de ese momento: la racha solo cuenta las entradas permitidas.
        String estado = decidirAcceso(socio).estado();
        LocalDate hoy = FechaNegocio.hoy();
        Asistencia deHoy = asistenciaRepository
                .findFirstBySocioUsuarioIdAndEstadoAccesoAndFechaHoraGreaterThanEqualAndFechaHoraLessThanOrderByFechaHoraAsc(
                        socio.getUsuarioId(), estado, enElServidor(hoy), enElServidor(hoy.plusDays(1)))
                .orElse(null);
        if (deHoy != null) {
            if (qrTokenHash != null) {
                asistenciaRepository.anotarReingreso(qrTokenHash, deHoy.getGimnasioId(), deHoy.getId(), FechaNegocio.instante());
            }
            return new Entrada(deHoy, true);
        }

        Asistencia asistencia = new Asistencia();
        asistencia.setSocio(socio);
        asistencia.setFechaHora(LocalDateTime.ofInstant(FechaNegocio.instante(), ZoneId.systemDefault()));
        asistencia.setQrTokenHash(qrTokenHash);
        asistencia.setEstadoAcceso(estado);

        Asistencia asistenciaGuardada = asistenciaRepository.save(asistencia);
        if (qrTokenHash != null) {
            asistenciaRepository.flush();
        }
        return new Entrada(asistenciaGuardada, false);
    }

    /** La medianoche del gimnasio en el reloj del servidor, que es como se guardan las entradas. */
    private static LocalDateTime enElServidor(LocalDate dia) {
        return dia.atStartOfDay(FechaNegocio.zona()).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
    }

    private static String mensaje(Entrada entrada, DecisionAcceso decision) {
        return entrada.reingreso() && decision.permitido()
                ? "Ya había entrado hoy a las " + HORA.format(FechaNegocio.enElGimnasio(entrada.asistencia().getFechaHora()))
                        + ". Puede volver a pasar."
                : decision.mensaje();
    }

    private AsistenciaQrValidationResponse consultarEstadoQrValidacion(UUID sessionId, String tokenHash, boolean expirado) {
        return asistenciaRepository.findByQrTokenHash(tokenHash).map(asistencia -> new Entrada(asistencia, false))
                .or(() -> asistenciaRepository.buscarPorReingreso(tokenHash, TenantContext.gimnasioActual())
                        .map(asistencia -> new Entrada(asistencia, true)))
                .map(entrada -> construirRespuestaValidacion(entrada, sessionId))
                .orElseGet(() -> AsistenciaQrValidationResponse.builder()
                        .sessionId(sessionId)
                        .estado(expirado ? "Expirado" : "Pendiente")
                        .mensaje(expirado
                                ? "QR expirado. Genera uno nuevo."
                                : "Esperando validación desde la app móvil.")
                        .build());
    }

    private AsistenciaQrValidationResponse construirRespuestaValidacion(Entrada entrada, UUID sessionId) {
        Asistencia asistencia = entrada.asistencia();
        Socio socio = asistencia.getSocio();
        MembresiaSocio membresiaActiva = membresiaSocioRepository
                .findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa")
                .orElse(null);
        String tipoMembresia = membresiaActiva != null
                ? membresiaActiva.getTipoMembresia().getNombre()
                : "Sin membresia";
        DecisionAcceso decision = decidirAcceso(socio, membresiaActiva);
        String estado = decision.estado();

        return AsistenciaQrValidationResponse.builder()
                .id(asistencia.getId())
                .sessionId(sessionId)
                .socioId(socio.getUsuarioId())
                .socio(socio.getNombres() + " " + socio.getApellidos())
                .fotoUrl(socio.getUsuario() != null ? socio.getUsuario().getFotoUrl() : null)
                .membresia(tipoMembresia)
                .tipoMembresia(tipoMembresia)
                .estadoAcceso(socio.getEstadoAcceso())
                .fechaVencimiento(membresiaActiva != null ? membresiaActiva.getFechaVencimiento() : null)
                .estado(estado)
                .fechaHora(FechaNegocio.enElGimnasio(asistencia.getFechaHora()))
                .mensaje(mensaje(entrada, decision))
                .reingreso(entrada.reingreso())
                .build();
    }

    /**
     * Decision de acceso unica para el check-in manual y por QR. La entrada se registra igual
     * (queda el intento en el historial), pero el estado solo dice "Permitido" si la cuenta
     * esta habilitada, el socio no esta suspendido y tiene una membresia activa y vigente.
     */
    public DecisionAcceso decidirAcceso(Socio socio) {
        MembresiaSocio membresiaActiva = membresiaSocioRepository
                .findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa")
                .orElse(null);
        return decidirAcceso(socio, membresiaActiva);
    }

    private DecisionAcceso decidirAcceso(Socio socio, MembresiaSocio membresiaActiva) {
        Usuario usuario = socio.getUsuario();
        if (usuario != null && !Boolean.TRUE.equals(usuario.getActivo())) {
            return new DecisionAcceso("Denegado",
                    "La cuenta del socio está desactivada. No permitas el ingreso.");
        }
        if ("Suspendido".equalsIgnoreCase(socio.getEstadoAcceso())) {
            return new DecisionAcceso("Suspendido",
                    "Acceso suspendido por administración. No permitas el ingreso.");
        }
        boolean vigente = membresiaActiva != null
                && (membresiaActiva.getFechaVencimiento() == null
                || !membresiaActiva.getFechaVencimiento().isBefore(FechaNegocio.hoy()));
        if (!vigente) {
            return new DecisionAcceso("Sin membresia",
                    "Entrada registrada sin membresía activa. El socio debe renovarla en recepción.");
        }
        if (socio.congeladoEl(FechaNegocio.hoy())) {
            return new DecisionAcceso("Denegado", "Su membresía está congelada hasta el "
                    + socio.getCongeladoHasta().format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy"))
                    + ". Si ya volvió, reanúdala en su ficha.");
        }
        return new DecisionAcceso("Permitido", "Asistencia validada.");
    }

    public record DecisionAcceso(String estado, String mensaje) {
        public boolean permitido() {
            return "Permitido".equals(estado);
        }
    }

    private QrSocioPayload validarTokenQrSocio(String token) {
        String[] partes = validarEstructuraToken(token, QR_SOCIO_PREFIX);

        UUID socioId;
        try {
            socioId = UUID.fromString(partes[1]);
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("QR inválido: socio incorrecto.");
        }

        validarFirmaYExpiracion(partes[1] + "|" + partes[2] + "|" + partes[3], partes[3], partes[4], true);
        return new QrSocioPayload(socioId, hashToken(String.join("|", partes)));
    }

    private QrWebPayload validarTokenQrWeb(String token, boolean rechazarExpirado) {
        String[] partes = validarEstructuraToken(token, QR_WEB_PREFIX);

        UUID sessionId;
        try {
            sessionId = UUID.fromString(partes[1]);
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("QR inválido: sesión incorrecta.");
        }

        boolean expirado = validarFirmaYExpiracion(
                partes[1] + "|" + partes[2] + "|" + partes[3],
                partes[3],
                partes[4],
                rechazarExpirado
        );
        return new QrWebPayload(sessionId, hashToken(String.join("|", partes)), expirado, Long.parseLong(partes[3]));
    }

    private String[] validarEstructuraToken(String token, String prefijoEsperado) {
        if (token == null || token.isBlank()) {
            throw new ReglaNegocioException("QR inválido: no se recibió el código.");
        }

        // El limite -1 conserva los campos vacios del final: con split("\\|") a secas, "T|" o
        // "T||" daban las mismas 5 partes con firma valida pero OTRO hash, y el mismo QR se
        // podia volver a usar agregandole separadores al final.
        String[] partes = token.split("\\|", -1);
        if (partes.length != 5 || !prefijoEsperado.equals(partes[0])) {
            throw new ReglaNegocioException("QR inválido para este gimnasio.");
        }
        for (String parte : partes) {
            if (parte.isEmpty() || !parte.equals(parte.strip())) {
                throw new ReglaNegocioException("QR inválido para este gimnasio.");
            }
        }
        return partes;
    }

    private boolean validarFirmaYExpiracion(String datos, String expiraTexto, String firmaRecibida, boolean rechazarExpirado) {
        String firmaEsperada = firmar(datos);
        if (!MessageDigest.isEqual(firmaEsperada.getBytes(StandardCharsets.UTF_8), firmaRecibida.getBytes(StandardCharsets.UTF_8))) {
            throw new ReglaNegocioException("QR inválido o alterado.");
        }

        long expiraEpoch;
        try {
            expiraEpoch = Long.parseLong(expiraTexto);
        } catch (NumberFormatException e) {
            throw new ReglaNegocioException("QR inválido: expiración incorrecta.");
        }

        boolean expirado = Instant.now().getEpochSecond() > expiraEpoch;
        if (expirado && rechazarExpirado) {
            throw new ReglaNegocioException("QR expirado. Solicita generar uno nuevo.");
        }
        return expirado;
    }

    private QrWebSessionStore.Session buscarSesionQrWeb(UUID sessionId) {
        QrWebSessionStore.Session sesion = sesionesQrWeb.buscar(sessionId).orElse(null);

        if (sesion == null) {
            throw new ReglaNegocioException("QR expirado o sesión no encontrada. Genera uno nuevo.");
        }

        if (sesion.expirado()) {
            throw new ReglaNegocioException("QR expirado. Solicita generar uno nuevo.");
        }

        return sesion;
    }


    private String firmar(String datos) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(qrSecret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] firma = mac.doFinal(datos.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(firma);
        } catch (Exception e) {
            throw new RuntimeException("No se pudo firmar el QR de asistencia.", e);
        }
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception e) {
            throw new RuntimeException("No se pudo validar el QR de asistencia.", e);
        }
    }

    private record QrSocioPayload(UUID socioId, String tokenHash) {
    }

    private record QrWebPayload(UUID sessionId, String tokenHash, boolean expirado, long expiraEpoch) {
    }

}
