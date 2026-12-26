package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ClaveDtos.ClaveRequest;
import ni.edu.uam.GimnasioAPI.dto.ClaveDtos.ClaveResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.security.Actor;
import ni.edu.uam.GimnasioAPI.security.CambiosDePeticion;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Claves para puertas y otros sistemas. Son 32 bytes al azar, así que basta guardar su SHA-256: no hay
 * forma de adivinarla probando ni de sacarla de la base.
 */
@Service
@RequiredArgsConstructor
public class ClaveAccesoService {

    public static final String PUERTA = "PUERTA";
    public static final String SISTEMA = "SISTEMA";
    private static final int MAXIMO = 50;
    private static final SecureRandom AZAR = new SecureRandom();
    private static final RowMapper<Clave> CLAVE = (rs, i) -> new Clave(rs.getObject("id", UUID.class), rs.getObject("gimnasio_id", UUID.class),
            rs.getString("tipo"), rs.getString("nombre"), rs.getObject("sucursal_id", UUID.class), rs.getBoolean("todas_las_sucursales"));

    private final JdbcTemplate jdbc;

    /** La clave con la que se está entrando. */
    public record Clave(UUID id, UUID gimnasioId, String tipo, String nombre, UUID sucursalId, boolean todasLasSucursales) {
    }

    public Optional<Clave> buscar(String clave, String tipo) {
        if (clave == null || clave.isBlank() || clave.length() > 100) {
            return Optional.empty();
        }
        Optional<Clave> hallada = jdbc.query("SELECT * FROM claves_acceso WHERE huella = ? AND tipo = ? AND quitada_en IS NULL",
                CLAVE, huella(clave.trim()), tipo).stream().findFirst();
        // Una vez por minuto basta para saber si sigue conectada.
        hallada.ifPresent(c -> jdbc.update("UPDATE claves_acceso SET usada_en = now() WHERE id = ? "
                + "AND (usada_en IS NULL OR usada_en < now() - interval '1 minute')", c.id()));
        return hallada;
    }

    /** Esa puerta, si es del gimnasio de la sesión y no la quitaron. */
    public Optional<Clave> puerta(UUID id) {
        return jdbc.query("SELECT * FROM claves_acceso WHERE id = ? AND gimnasio_id = ? AND tipo = ? AND quitada_en IS NULL",
                CLAVE, id, TenantContext.requireTenantId(), PUERTA).stream().findFirst();
    }

    @Transactional(readOnly = true)
    public List<ClaveResponse> listar() {
        return filas(null, null);
    }

    private List<ClaveResponse> filas(UUID id, String recienCreada) {
        return jdbc.query("SELECT c.*, s.nombre AS sucursal FROM claves_acceso c LEFT JOIN sucursales s ON s.id = c.sucursal_id "
                        + "WHERE c.gimnasio_id = ? AND c.quitada_en IS NULL AND (?::uuid IS NULL OR c.id = ?) ORDER BY c.creada_en",
                (rs, i) -> new ClaveResponse(rs.getObject("id", UUID.class), rs.getString("tipo"), rs.getString("nombre"),
                        rs.getObject("sucursal_id", UUID.class), rs.getString("sucursal"), rs.getBoolean("todas_las_sucursales"),
                        rs.getString("termina_en"), rs.getObject("creada_en", OffsetDateTime.class),
                        rs.getObject("usada_en", OffsetDateTime.class), recienCreada), TenantContext.requireTenantId(), id, id);
    }

    @Transactional
    public ClaveResponse crear(ClaveRequest datos) {
        boolean puerta = PUERTA.equals(datos.tipo());
        if (!puerta && !SISTEMA.equals(datos.tipo())) {
            throw new ReglaNegocioException("Elige si la clave es para una puerta o para otro sistema.");
        }
        String nombre = datos.nombre() == null ? "" : datos.nombre().trim();
        if (nombre.length() < 2 || nombre.length() > 80) {
            throw new ReglaNegocioException("Ponle un nombre de entre 2 y 80 letras para reconocerla.");
        }
        UUID gimnasio = TenantContext.requireTenantId();
        if (puerta && Boolean.FALSE.equals(jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM sucursales WHERE id = ? AND gimnasio_id = ?)",
                Boolean.class, datos.sucursalId(), gimnasio))) {
            throw new ReglaNegocioException("Elige la sucursal de la puerta.");
        }
        Integer cuantas = jdbc.queryForObject("SELECT COUNT(*) FROM claves_acceso WHERE gimnasio_id = ? AND quitada_en IS NULL", Integer.class, gimnasio);
        if (cuantas != null && cuantas >= MAXIMO) {
            throw new ConflictoException("Ya hay " + MAXIMO + " claves. Quita las que no se usen.");
        }
        byte[] azar = new byte[32];
        AZAR.nextBytes(azar);
        String clave = (puerta ? "pta_" : "sis_") + Base64.getUrlEncoder().withoutPadding().encodeToString(azar);
        UUID id = jdbc.queryForObject("INSERT INTO claves_acceso (gimnasio_id, tipo, nombre, sucursal_id, todas_las_sucursales, huella, termina_en, creada_por) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING id", UUID.class, gimnasio, datos.tipo(), nombre, puerta ? datos.sucursalId() : null,
                puerta && Boolean.TRUE.equals(datos.todasLasSucursales()), huella(clave), clave.substring(clave.length() - 4), Actor.correo());
        CambiosDePeticion.anotarSobre(nombre);
        return filas(id, clave).get(0);
    }

    @Transactional
    public void quitar(UUID id) {
        filas(id, null).stream().findFirst().ifPresent(c -> CambiosDePeticion.anotarSobre(c.nombre()));
        if (jdbc.update("UPDATE claves_acceso SET quitada_en = now() WHERE id = ? AND gimnasio_id = ? AND quitada_en IS NULL",
                id, TenantContext.requireTenantId()) == 0) {
            throw new RecursoNoEncontradoException("Clave no encontrada");
        }
    }

    private static String huella(String clave) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(clave.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
