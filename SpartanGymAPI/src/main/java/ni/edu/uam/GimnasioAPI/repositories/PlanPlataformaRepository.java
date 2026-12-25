package ni.edu.uam.GimnasioAPI.repositories;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.AsignarPlanRequest;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.Cupo;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.PlanDelGimnasio;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.PlanRequest;
import ni.edu.uam.GimnasioAPI.dto.PlanDtos.PlanResponse;
import ni.edu.uam.GimnasioAPI.util.ModuloPlan;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Los planes y qué gimnasio tiene cuál. En SQL directo, como SuscripcionRepository: cada consulta nombra su gimnasio. */
@Repository
@RequiredArgsConstructor
public class PlanPlataformaRepository {

    private static final String PLANES = """
            SELECT p.*, (SELECT COUNT(*) FROM suscripciones s WHERE s.plan_id = p.id) AS gimnasios
              FROM planes_plataforma p
            """;

    private final JdbcTemplate jdbcTemplate;

    public List<PlanResponse> listar() {
        return jdbcTemplate.query(PLANES + " ORDER BY p.activo DESC, p.moneda, p.precio, LOWER(p.nombre)", PlanPlataformaRepository::plan);
    }

    public Optional<PlanResponse> buscar(UUID id) {
        return jdbcTemplate.query(PLANES + " WHERE p.id = ?", PlanPlataformaRepository::plan, id).stream().findFirst();
    }

    /** Hasta que termine la transacción, nadie más cambia, quita ni asigna este plan. */
    public void bloquear(UUID id) {
        jdbcTemplate.query("SELECT id FROM planes_plataforma WHERE id = ? FOR UPDATE", fila -> { }, id);
    }

    public UUID crear(PlanRequest plan) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO planes_plataforma
                    (nombre, descripcion, precio, moneda, max_sucursales, max_personal, max_socios, modulos, activo, publico)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id
                """, UUID.class, plan.nombre().trim(), limpio(plan.descripcion()), plan.precio(), plan.moneda(),
                plan.maxSucursales(), plan.maxPersonal(), plan.maxSocios(), textos(plan.modulos()), plan.activo(),
                Boolean.TRUE.equals(plan.publico()));
    }

    public void actualizar(UUID id, PlanRequest plan) {
        jdbcTemplate.update("""
                UPDATE planes_plataforma
                   SET nombre = ?, descripcion = ?, precio = ?, moneda = ?, max_sucursales = ?, max_personal = ?,
                       max_socios = ?, modulos = ?, activo = ?, publico = ?
                 WHERE id = ?
                """, plan.nombre().trim(), limpio(plan.descripcion()), plan.precio(), plan.moneda(), plan.maxSucursales(),
                plan.maxPersonal(), plan.maxSocios(), textos(plan.modulos()), plan.activo(),
                Boolean.TRUE.equals(plan.publico()), id);
    }

    public void eliminar(UUID id) {
        jdbcTemplate.update("DELETE FROM planes_plataforma WHERE id = ?", id);
    }

    /** Los que tienen el plan y pagan justo ese precio base. */
    public List<UUID> gimnasiosConPrecio(UUID planId, BigDecimal precio, String moneda) {
        return jdbcTemplate.queryForList("""
                SELECT gimnasio_id FROM suscripciones
                 WHERE plan_id = ? AND precio_base = ? AND moneda_cobro = ? ORDER BY gimnasio_id
                """, UUID.class, planId, precio, moneda);
    }

    public void asignar(UUID gimnasioId, AsignarPlanRequest datos) {
        jdbcTemplate.update("""
                UPDATE suscripciones
                   SET plan_id = ?, sucursales_adicionales = ?, personal_adicional = ?, socios_adicionales = ?,
                       modulos_adicionales = ?
                 WHERE gimnasio_id = ?
                """, datos.planId(), datos.sucursalesAdicionales(), datos.personalAdicional(), datos.sociosAdicionales(),
                textos(datos.modulosAdicionales()), gimnasioId);
    }

    // --- El plan de un gimnasio ---

    /** Lo que se compara antes de crear algo. */
    public record Limites(Integer sucursales, Integer personal, Integer socios) {}

    /** Todo en null si no tiene plan. */
    public Limites limites(UUID gimnasioId) {
        return jdbcTemplate.query("""
                SELECT p.max_sucursales + s.sucursales_adicionales AS sucursales,
                       p.max_personal + s.personal_adicional AS personal,
                       p.max_socios + s.socios_adicionales AS socios
                  FROM suscripciones s JOIN planes_plataforma p ON p.id = s.plan_id
                 WHERE s.gimnasio_id = ?
                """, (fila, numero) -> new Limites(entero(fila, "sucursales"), entero(fila, "personal"), entero(fila, "socios")),
                gimnasioId).stream().findFirst().orElse(new Limites(null, null, null));
    }

    /** Todos si no tiene plan. */
    public List<ModuloPlan> modulos(UUID gimnasioId) {
        return jdbcTemplate.query("""
                SELECT p.modulos || s.modulos_adicionales AS modulos
                  FROM suscripciones s JOIN planes_plataforma p ON p.id = s.plan_id
                 WHERE s.gimnasio_id = ?
                """, (fila, numero) -> modulos(fila, "modulos"), gimnasioId).stream().findFirst().orElseGet(ModuloPlan::todos);
    }

    public PlanDelGimnasio delGimnasio(UUID gimnasioId, LocalDate hoy) {
        long sucursales = sucursales(gimnasioId);
        long personal = personal(gimnasioId);
        long socios = sociosConMembresia(gimnasioId, hoy);
        return jdbcTemplate.query("""
                SELECT p.id, p.nombre, p.max_sucursales + s.sucursales_adicionales AS sucursales,
                       p.max_personal + s.personal_adicional AS personal, p.max_socios + s.socios_adicionales AS socios,
                       s.sucursales_adicionales, s.personal_adicional, s.socios_adicionales,
                       p.modulos || s.modulos_adicionales AS modulos, s.modulos_adicionales
                  FROM suscripciones s JOIN planes_plataforma p ON p.id = s.plan_id
                 WHERE s.gimnasio_id = ?
                """, (fila, numero) -> new PlanDelGimnasio(
                        fila.getObject("id", UUID.class),
                        fila.getString("nombre"),
                        new Cupo(sucursales, entero(fila, "sucursales"), fila.getInt("sucursales_adicionales")),
                        new Cupo(personal, entero(fila, "personal"), fila.getInt("personal_adicional")),
                        new Cupo(socios, entero(fila, "socios"), fila.getInt("socios_adicionales")),
                        modulos(fila, "modulos"),
                        modulos(fila, "modulos_adicionales")),
                gimnasioId).stream().findFirst().orElseGet(() -> new PlanDelGimnasio(null, null,
                        new Cupo(sucursales, null, 0), new Cupo(personal, null, 0), new Cupo(socios, null, 0),
                        ModuloPlan.todos(), List.of()));
    }

    /** Dos altas a la vez no pueden ocupar el mismo último lugar: la segunda espera y vuelve a contar. */
    public void bloquearGimnasio(UUID gimnasioId) {
        jdbcTemplate.query("SELECT id FROM gimnasios WHERE id = ? FOR NO KEY UPDATE", fila -> { }, gimnasioId);
    }

    public long sucursales(UUID gimnasioId) {
        return contar("SELECT COUNT(*) FROM sucursales WHERE gimnasio_id = ?", gimnasioId);
    }

    /** Cuentas activas que no son de socios, con los administradores. */
    public long personal(UUID gimnasioId) {
        return contar("""
                SELECT COUNT(*) FROM usuarios u JOIN roles r ON r.id = u.rol_id
                 WHERE u.gimnasio_id = ? AND u.activo AND r.nombre <> 'ROLE_SOCIO'
                """, gimnasioId);
    }

    public long sociosConMembresia(UUID gimnasioId, LocalDate hoy) {
        return contar("""
                SELECT COUNT(DISTINCT m.socio_id) FROM membresias_socio m JOIN usuarios u ON u.id = m.socio_id
                 WHERE m.gimnasio_id = ? AND m.estado = 'Activa' AND m.fecha_vencimiento >= ? AND u.activo
                """, gimnasioId, hoy);
    }

    private long contar(String consulta, Object... datos) {
        Long cantidad = jdbcTemplate.queryForObject(consulta, Long.class, datos);
        return cantidad == null ? 0 : cantidad;
    }

    private static PlanResponse plan(ResultSet fila, int numero) throws SQLException {
        return new PlanResponse(fila.getObject("id", UUID.class), fila.getString("nombre"), fila.getString("descripcion"),
                fila.getBigDecimal("precio"), fila.getString("moneda"), entero(fila, "max_sucursales"),
                entero(fila, "max_personal"), entero(fila, "max_socios"), modulos(fila, "modulos"),
                fila.getBoolean("activo"), fila.getLong("gimnasios"), fila.getBoolean("publico"));
    }

    private static Integer entero(ResultSet fila, String columna) throws SQLException {
        return fila.getObject(columna, Integer.class);
    }

    /** Sin repetir y en el orden de siempre. */
    private static List<ModuloPlan> modulos(ResultSet fila, String columna) throws SQLException {
        Set<ModuloPlan> modulos = EnumSet.noneOf(ModuloPlan.class);
        Arrays.stream((String[]) fila.getArray(columna).getArray()).map(ModuloPlan::valueOf).forEach(modulos::add);
        return List.copyOf(modulos);
    }

    private static String[] textos(Collection<ModuloPlan> modulos) {
        return modulos == null ? new String[0] : modulos.stream().map(Enum::name).sorted().toArray(String[]::new);
    }

    private static String limpio(String texto) {
        return texto == null || texto.isBlank() ? null : texto.trim();
    }
}
