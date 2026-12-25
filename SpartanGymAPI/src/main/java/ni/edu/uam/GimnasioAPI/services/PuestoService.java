package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PuestoDtos.MisPermisos;
import ni.edu.uam.GimnasioAPI.dto.PuestoDtos.PermisoResponse;
import ni.edu.uam.GimnasioAPI.dto.PuestoDtos.PuestoRequest;
import ni.edu.uam.GimnasioAPI.dto.PuestoDtos.PuestoResponse;
import ni.edu.uam.GimnasioAPI.dto.PuestoDtos.Puestos;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.security.CambiosDePeticion;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.Permiso;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Los puestos de un gimnasio: «Cajera», «Encargado»… Cada uno parte de un rol y le quita lo que no toca. */
@Service
@RequiredArgsConstructor
public class PuestoService {

    private static final List<String> ROLES = List.of("ROLE_ADMIN", "ROLE_RECEPCIONISTA", "ROLE_ENTRENADOR");

    private final JdbcTemplate jdbc;

    /** Vacío si no tiene puesto. */
    public Optional<Set<Permiso>> permisosDe(UUID usuarioId) {
        return jdbc.queryForList("SELECT u.permisos FROM personal p JOIN puestos u ON u.id = p.puesto_id WHERE p.usuario_id = ?",
                String.class, usuarioId).stream().findFirst().map(Permiso::leer);
    }

    public MisPermisos mios(UUID usuarioId) {
        return jdbc.query("SELECT u.nombre, u.permisos FROM personal p JOIN puestos u ON u.id = p.puesto_id WHERE p.usuario_id = ?",
                (rs, i) -> new MisPermisos(false, rs.getString("nombre"), nombres(Permiso.leer(rs.getString("permisos")))), usuarioId)
                .stream().findFirst().orElseGet(() -> new MisPermisos(true, null, List.of()));
    }

    @Transactional(readOnly = true)
    public Puestos listar() {
        List<PermisoResponse> permisos = Arrays.stream(Permiso.values())
                .map(p -> new PermisoResponse(p.name(), p.nombre(), ROLES.stream().filter(p::aplicaA).toList())).toList();
        return new Puestos(buscar(null), permisos);
    }

    Map<UUID, String> nombres() {
        Map<UUID, String> nombres = new HashMap<>();
        jdbc.query("SELECT id, nombre FROM puestos WHERE gimnasio_id = ?",
                rs -> { nombres.put(rs.getObject("id", UUID.class), rs.getString("nombre")); }, TenantContext.requireTenantId());
        return nombres;
    }

    private List<PuestoResponse> buscar(UUID id) {
        return jdbc.query("SELECT u.*, (SELECT COUNT(*) FROM personal p WHERE p.puesto_id = u.id) AS personas FROM puestos u "
                        + "WHERE u.gimnasio_id = ? AND (?::uuid IS NULL OR u.id = ?) ORDER BY LOWER(u.nombre)",
                (rs, i) -> new PuestoResponse(rs.getObject("id", UUID.class), rs.getString("nombre"), rs.getString("rol"),
                        nombres(Permiso.leer(rs.getString("permisos"))), rs.getInt("personas")), TenantContext.requireTenantId(), id, id);
    }

    public PuestoResponse exigir(UUID id) {
        return buscar(id).stream().findFirst().orElseThrow(() -> new RecursoNoEncontradoException("Puesto no encontrado"));
    }

    @Transactional
    public PuestoResponse crear(PuestoRequest datos) {
        if (datos.rol() == null || !ROLES.contains(datos.rol())) {
            throw new ReglaNegocioException("Elige de qué rol parte el puesto.");
        }
        try {
            CambiosDePeticion.anotarSobre(nombre(datos));
            return exigir(jdbc.queryForObject("INSERT INTO puestos (gimnasio_id, nombre, rol, permisos) VALUES (?, ?, ?, ?) RETURNING id",
                    UUID.class, TenantContext.requireTenantId(), nombre(datos), datos.rol(), permisos(datos, datos.rol())));
        } catch (DuplicateKeyException e) {
            throw new ConflictoException("Ya hay un puesto con ese nombre.");
        }
    }

    /** El rol no cambia: a quien ya lo tiene le cambiaría el panel entero. */
    @Transactional
    public PuestoResponse cambiar(UUID id, PuestoRequest datos) {
        PuestoResponse actual = exigir(id);
        try {
            jdbc.update("UPDATE puestos SET nombre = ?, permisos = ? WHERE id = ? AND gimnasio_id = ?",
                    nombre(datos), permisos(datos, actual.rol()), id, TenantContext.requireTenantId());
        } catch (DuplicateKeyException e) {
            throw new ConflictoException("Ya hay un puesto con ese nombre.");
        }
        PuestoResponse nuevo = exigir(id);
        CambiosDePeticion.anotarSobre(nuevo.nombre());
        CambiosDePeticion.anotar("Permisos", String.join(", ", actual.permisos()), String.join(", ", nuevo.permisos()));
        return nuevo;
    }

    @Transactional
    public void quitar(UUID id) {
        PuestoResponse puesto = exigir(id);
        CambiosDePeticion.anotarSobre(puesto.nombre());
        try {
            if (puesto.personas() > 0) {
                throw new ConflictoException("Hay personal con este puesto. Dale otro antes de quitarlo.");
            }
            jdbc.update("DELETE FROM puestos WHERE id = ? AND gimnasio_id = ?", id, TenantContext.requireTenantId());
        } catch (DataIntegrityViolationException e) {
            throw new ConflictoException("Hay personal con este puesto. Dale otro antes de quitarlo.");
        }
    }

    private static String nombre(PuestoRequest datos) {
        String nombre = datos.nombre() == null ? "" : datos.nombre().trim();
        if (nombre.length() < 2 || nombre.length() > 60) {
            throw new ReglaNegocioException("El nombre del puesto lleva entre 2 y 60 letras.");
        }
        return nombre;
    }

    private static String permisos(PuestoRequest datos, String rol) {
        Set<String> validos = Permiso.de(rol).stream().map(Enum::name).collect(Collectors.toSet());
        Set<String> pedidos = new LinkedHashSet<>(datos.permisos() == null ? List.of() : datos.permisos());
        if (!validos.containsAll(pedidos)) {
            throw new ReglaNegocioException("Ese rol no puede tener alguno de esos permisos.");
        }
        return Stream.of(Permiso.values()).map(Enum::name).filter(pedidos::contains).collect(Collectors.joining(","));
    }

    private static List<String> nombres(Set<Permiso> permisos) {
        return permisos.stream().map(Enum::name).toList();
    }
}
