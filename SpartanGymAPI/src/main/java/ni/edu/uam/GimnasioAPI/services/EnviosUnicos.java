package ni.edu.uam.GimnasioAPI.services;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.exceptions.EnvioRepetidoDistintoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.regex.Pattern;

/**
 * Los envíos que crean dinero o rutinas se hacen una sola vez por Idempotency-Key.
 *
 * <p>La clave vale dentro de un gimnasio y un usuario. Se anota en la misma transacción que el cambio:
 * el segundo envío a la vez espera en la llave primaria y, cuando el primero termina, recibe su misma
 * respuesta. Si el primero falla, no queda nada anotado y la clave sigue sirviendo.
 * Sin clave todo funciona como antes (las apps instaladas no la mandan).
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class EnviosUnicos {

    public static final String CABECERA = "Idempotency-Key";
    /** Marca la respuesta que ya estaba guardada: quien envía no puede decir que acaba de crearlo. */
    public static final String CABECERA_REPETIDO = "Idempotency-Replayed";
    private static final Pattern CLAVE_VALIDA = Pattern.compile("[A-Za-z0-9_-]{8,80}");
    private static final int DIAS_QUE_SE_GUARDAN = 7;

    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager transacciones;
    private final ObjectMapper objectMapper;

    /**
     * @param datos  lo que se envió, tal como llegó: un reintento tiene que traer lo mismo.
     * @param accion el cambio. Su resultado es el cuerpo de la respuesta, la primera vez y en cada reintento.
     */
    public ResponseEntity<Object> unaVez(Object datos, Supplier<?> accion) {
        HttpServletRequest peticion = peticionActual();
        String clave = peticion == null ? null : peticion.getHeader(CABECERA);
        if (clave == null || clave.isBlank()) {
            return ResponseEntity.ok(accion.get());
        }
        if (!CLAVE_VALIDA.matcher(clave).matches()) {
            throw new ReglaNegocioException("La clave del envío no es válida.");
        }
        UUID gimnasio = TenantContext.requireTenantId();
        UUID usuario = usuarioActual();
        // Antes de ejecutar: algunos servicios completan los datos que reciben.
        String huella = huella(peticion.getMethod() + " " + peticion.getRequestURI() + "\n"
                + objectMapper.writeValueAsString(datos));

        AtomicBoolean repetido = new AtomicBoolean();
        String respuesta = new TransactionTemplate(transacciones).execute(estado -> {
            int anotada = jdbc.update("INSERT INTO envios_procesados (gimnasio_id, usuario_id, clave, huella) "
                    + "VALUES (?, ?, ?, ?) ON CONFLICT DO NOTHING", gimnasio, usuario, clave, huella);
            if (anotada == 0) {
                Map<String, Object> anterior = jdbc.queryForMap("SELECT huella, respuesta FROM envios_procesados "
                        + "WHERE gimnasio_id = ? AND usuario_id = ? AND clave = ?", gimnasio, usuario, clave);
                if (!huella.equals(anterior.get("huella"))) {
                    throw new EnvioRepetidoDistintoException();
                }
                repetido.set(true);
                return (String) anterior.get("respuesta");
            }
            String nueva = objectMapper.writeValueAsString(accion.get());
            jdbc.update("UPDATE envios_procesados SET respuesta = ? WHERE gimnasio_id = ? AND usuario_id = ? AND clave = ?",
                    nueva, gimnasio, usuario, clave);
            return nueva;
        });
        var guardada = ResponseEntity.ok().contentType(new MediaType(MediaType.APPLICATION_JSON, StandardCharsets.UTF_8));
        if (repetido.get()) {
            guardada.header(CABECERA_REPETIDO, "true");
        }
        return guardada.body(respuesta);
    }

    /** Un reintento llega a los segundos o minutos: pasados unos días la clave ya no hace falta. */
    @Scheduled(cron = "0 30 3 * * *")
    public void borrarViejos() {
        int borradas = jdbc.update("DELETE FROM envios_procesados WHERE creado < now() - make_interval(days => ?)",
                DIAS_QUE_SE_GUARDAN);
        if (borradas > 0) {
            log.info("Claves de envío borradas: {}", borradas);
        }
    }

    private static HttpServletRequest peticionActual() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes atributos
                ? atributos.getRequest()
                : null;
    }

    private static UUID usuarioActual() {
        Object principal = SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        return ((UserDetailsImpl) principal).getUsuario().getId();
    }

    private static String huella(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
