package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TenantLookupService {

    private final JdbcTemplate jdbcTemplate;

    /** Sin suscripción no hay fecha, y sin fecha no se suspende nadie. */
    private static final String GIMNASIOS =
            "SELECT g.id, g.activo, s.vence_el FROM gimnasios g LEFT JOIN suscripciones s ON s.gimnasio_id = g.id ";

    /** Las dos suspensiones: la manual está guardada y la de pago sale de la fecha de hoy. */
    private record Servicio(UUID id, boolean activo, boolean suspendidoPorPago) {
        boolean funciona() {
            return activo && !suspendidoPorPago;
        }
    }

    /** Nunca devuelve la plataforma: ahí no se entra ni se consulta nada con un slug. */
    public Optional<UUID> buscarGimnasioActivoPorSlug(String slug) {
        return porSlug(slug).filter(Servicio::funciona).map(Servicio::id);
    }

    /** El que la plataforma suspendió a mano: existe, pero no atiende nada. */
    public boolean suspendidoAMano(String slug) {
        return porSlug(slug).map(gimnasio -> !gimnasio.activo()).orElse(false);
    }

    /** Solo si lo único que lo detiene es el pago. */
    public Optional<UUID> buscarSuspendidoPorPagoPorSlug(String slug) {
        return porSlug(slug).filter(gimnasio -> gimnasio.activo() && gimnasio.suspendidoPorPago()).map(Servicio::id);
    }

    public boolean gimnasioActivo(UUID gimnasioId) {
        return porId(gimnasioId).map(Servicio::funciona).orElse(false);
    }

    /** Aunque también esté suspendido a mano, no: manda esa, que no se arregla pagando. */
    public boolean suspendidoPorPago(UUID gimnasioId) {
        return porId(gimnasioId).map(gimnasio -> gimnasio.activo() && gimnasio.suspendidoPorPago()).orElse(false);
    }

    /** Los gimnasios de verdad: la plataforma no tiene socios ni membresías que procesar. */
    public List<UUID> listarGimnasiosActivos() {
        return consultar("WHERE g.activo AND NOT g.es_plataforma ORDER BY g.fecha_alta, g.id").stream()
                .filter(Servicio::funciona).map(Servicio::id).toList();
    }

    /**
     * Si esa sesión, ahora mismo, es de un dueño. El token ya viene con la firma comprobada, pero dice
     * lo que la cuenta era al emitirlo. Un superadmin dentro de un gimnasio cuenta como su administrador.
     */
    public boolean esSesionDeDueno(UUID gimnasioId, String correo, int version) {
        return Boolean.TRUE.equals(jdbcTemplate.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM usuarios u JOIN roles r ON r.id = u.rol_id
                                WHERE u.gimnasio_id = ? AND LOWER(u.email) = LOWER(?) AND u.activo AND u.auth_version = ?
                                  AND r.nombre IN ('ROLE_ADMIN', 'ROLE_SUPERADMIN'))
                """, Boolean.class, gimnasioId, correo, version));
    }

    private Optional<Servicio> porSlug(String slug) {
        return consultar("WHERE LOWER(BTRIM(g.slug)) = LOWER(BTRIM(?)) AND NOT g.es_plataforma", slug).stream().findFirst();
    }

    private Optional<Servicio> porId(UUID gimnasioId) {
        return consultar("WHERE g.id = ?", gimnasioId).stream().findFirst();
    }

    private List<Servicio> consultar(String condicion, Object... parametros) {
        LocalDate hoy = FechaNegocio.hoy();
        return jdbcTemplate.query(GIMNASIOS + condicion,
                (fila, numero) -> new Servicio(fila.getObject("id", UUID.class), fila.getBoolean("activo"),
                        ReglaSuscripcion.suspendido(fila.getObject("vence_el", LocalDate.class), hoy)),
                parametros);
    }

    public boolean correoUsuarioEnUso(String correo) {
        Boolean existe = jdbcTemplate.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM usuarios WHERE LOWER(email) = LOWER(?))",
                Boolean.class,
                correo
        );
        return Boolean.TRUE.equals(existe);
    }
}
