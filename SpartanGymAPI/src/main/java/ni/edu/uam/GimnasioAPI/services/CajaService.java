package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.CajaDtos.CajaAbierta;
import ni.edu.uam.GimnasioAPI.dto.CajaDtos.CerrarCajaRequest;
import ni.edu.uam.GimnasioAPI.dto.CajaDtos.CierreCaja;
import ni.edu.uam.GimnasioAPI.dto.CajaDtos.MetodoCaja;
import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import ni.edu.uam.GimnasioAPI.security.CambiosDePeticion;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * El cierre de caja de una sucursal. Cada cobro queda marcado con el cierre que lo contó, así que
 * ninguno falta ni se cuenta dos veces aunque se cobre mientras alguien cierra. Lo que se anula
 * después de cerrado sale de la caja abierta: un cierre guardado no cambia.
 */
@Service
@RequiredArgsConstructor
public class CajaService {

    private static final List<String> METODOS = List.of("Efectivo", "Tarjeta", "Transferencia");
    private static final BigDecimal MAXIMO = new BigDecimal("9999999999.99");

    /** Cobros y movimientos en una sola forma: método, si es gasto, monto, y en qué cierres entró. */
    private static final String REGISTROS = """
            (SELECT p.metodo_pago AS metodo, FALSE AS es_gasto, p.monto, p.sucursal_id, p.fecha_transaccion AS fecha,
                    p.estado = 'Anulado' AS anulado, p.cierre_id, p.cierre_anulacion_id
               FROM pagos p WHERE p.estado IN ('Confirmado', 'Anulado')
             UNION ALL
             SELECT m.metodo, LOWER(m.tipo) = 'gasto', m.monto, m.sucursal_id, m.fecha_transaccion,
                    m.anulado_en IS NOT NULL, m.cierre_id, m.cierre_anulacion_id
               FROM movimientos_financieros m) r""";

    private final JdbcTemplate jdbc;
    private final SucursalRepository sucursalRepository;
    private final UsuarioRepository usuarioRepository;
    private final AlcanceSucursal alcanceSucursal;

    @Transactional(readOnly = true)
    public CajaAbierta abierta(UUID sucursalId, Authentication auth) {
        Sucursal sucursal = elegir(sucursalId, auth);
        LocalDateTime inicio = primerDia(sucursal.getId());
        String nuevos = "cierre_id IS NULL AND NOT anulado AND fecha >= ?";
        String devueltos = "cierre_id IS NOT NULL AND anulado AND cierre_anulacion_id IS NULL";
        List<MetodoCaja> metodos = metodos(nuevos, devueltos, "sucursal_id = ?", inicio, sucursal.getId());
        Long registros = jdbc.queryForObject("SELECT COUNT(*) FROM " + REGISTROS + " WHERE ((" + nuevos + ") OR (" + devueltos
                + ")) AND sucursal_id = ?", Long.class, inicio, sucursal.getId());
        LocalDateTime desde = jdbc.queryForObject("SELECT COALESCE(MAX(hasta), ?) FROM cierres_caja WHERE sucursal_id = ?",
                LocalDateTime.class, inicio, sucursal.getId());
        return new CajaAbierta(sucursal.getId(), sucursal.getNombre(), FechaNegocio.enElGimnasio(desde), registros == null ? 0 : registros,
                metodos, neto(metodos), metodos.get(0).neto());
    }

    @Transactional
    public CierreCaja cerrar(CerrarCajaRequest datos, Authentication auth) {
        BigDecimal contado = monto(datos.contado(), "Escribe cuánto efectivo contaste.");
        BigDecimal fondo = datos.fondo() == null ? BigDecimal.ZERO : monto(datos.fondo(), "El fondo no es válido.");
        String nota = datos.nota() == null || datos.nota().isBlank() ? null : datos.nota().trim();
        if (nota != null && nota.length() > 255) {
            throw new ReglaNegocioException("La nota admite hasta 255 caracteres.");
        }
        Sucursal sucursal = elegir(datos.sucursalId(), auth);
        // De uno en uno: el segundo cierre espera y ya no encuentra nada que contar.
        jdbc.queryForObject("SELECT id FROM sucursales WHERE id = ? FOR UPDATE", UUID.class, sucursal.getId());

        LocalDateTime inicio = primerDia(sucursal.getId());
        LocalDateTime ahora = LocalDateTime.now();
        UUID id = jdbc.queryForObject("""
                INSERT INTO cierres_caja (gimnasio_id, sucursal_id, desde, hasta, fondo, neto, esperado, contado, nota, cerrado_por)
                VALUES (?, ?, (SELECT COALESCE(MAX(hasta), ?) FROM cierres_caja WHERE sucursal_id = ?), ?, ?, 0, 0, ?, ?, ?)
                RETURNING id""", UUID.class, TenantContext.requireTenantId(), sucursal.getId(), inicio, sucursal.getId(),
                ahora, fondo, contado, nota, auth.getName());

        int registros = 0;
        for (String tabla : List.of("pagos", "movimientos_financieros")) {
            String vigente = tabla.equals("pagos") ? "estado = 'Confirmado'" : "anulado_en IS NULL";
            registros += jdbc.update("UPDATE " + tabla + " SET cierre_id = ? WHERE sucursal_id = ? AND cierre_id IS NULL AND "
                    + vigente + " AND fecha_transaccion >= ?", id, sucursal.getId(), inicio);
            registros += jdbc.update("UPDATE " + tabla + " SET cierre_anulacion_id = ? WHERE sucursal_id = ? AND cierre_id IS NOT NULL "
                    + "AND cierre_id <> ? AND anulado_en IS NOT NULL AND cierre_anulacion_id IS NULL", id, sucursal.getId(), id);
        }
        if (registros == 0) {
            throw new ConflictoException("No hay cobros ni gastos nuevos desde el último cierre.");
        }
        List<MetodoCaja> metodos = delCierre(id);
        BigDecimal esperado = fondo.add(metodos.get(0).neto());
        if (esperado.compareTo(contado) != 0 && nota == null) {
            throw new ReglaNegocioException("Lo contado no coincide con lo esperado: escribe en la nota qué pasó.");
        }
        jdbc.update("UPDATE cierres_caja SET neto = ?, esperado = ? WHERE id = ?", neto(metodos), esperado, id);
        CambiosDePeticion.anotarSobre(sucursal.getNombre());
        CambiosDePeticion.anotar("Contado", esperado.toPlainString(), contado.toPlainString());
        return buscar(id).orElseThrow();
    }

    /** Los últimos 60. Recepción, los de su sucursal; administración, los de todas o los de la que pida. */
    @Transactional(readOnly = true)
    public List<CierreCaja> cierres(UUID sucursalId, Authentication auth) {
        UUID cual = alcanceSucursal.sucursalRestringida(usuario(auth)).orElse(null);
        if (sucursalId != null) {
            cual = elegir(sucursalId, auth).getId();
        }
        String base = SELECT_CIERRE + " WHERE c.gimnasio_id = ?";
        return cual == null
                ? jdbc.query(base + " ORDER BY c.hasta DESC LIMIT 60", fila(null), TenantContext.requireTenantId())
                : jdbc.query(base + " AND c.sucursal_id = ? ORDER BY c.hasta DESC LIMIT 60", fila(null), TenantContext.requireTenantId(), cual);
    }

    @Transactional(readOnly = true)
    public CierreCaja cierre(UUID id, Authentication auth) {
        CierreCaja cierre = buscar(id).orElseThrow(() -> new RecursoNoEncontradoException("Cierre no encontrado"));
        if (!alcanceSucursal.alcanza(usuario(auth), cierre.sucursalId())) {
            throw new AccesoDenegadoException("Ese cierre es de otra sucursal.");
        }
        return cierre;
    }

    private static final String SELECT_CIERRE = "SELECT c.*, s.nombre AS sucursal FROM cierres_caja c JOIN sucursales s ON s.id = c.sucursal_id";

    private Optional<CierreCaja> buscar(UUID id) {
        return jdbc.query(SELECT_CIERRE + " WHERE c.gimnasio_id = ? AND c.id = ?", fila(delCierre(id)),
                TenantContext.requireTenantId(), id).stream().findFirst();
    }

    private static RowMapper<CierreCaja> fila(List<MetodoCaja> metodos) {
        return (rs, i) -> new CierreCaja(rs.getObject("id", UUID.class), rs.getObject("sucursal_id", UUID.class), rs.getString("sucursal"),
                FechaNegocio.enElGimnasio(rs.getObject("desde", LocalDateTime.class)),
                FechaNegocio.enElGimnasio(rs.getObject("hasta", LocalDateTime.class)),
                rs.getBigDecimal("fondo"), rs.getBigDecimal("neto"), rs.getBigDecimal("esperado"), rs.getBigDecimal("contado"),
                rs.getBigDecimal("contado").subtract(rs.getBigDecimal("esperado")), rs.getString("nota"), rs.getString("cerrado_por"), metodos);
    }

    private List<MetodoCaja> delCierre(UUID id) {
        return metodos("cierre_id = ?", "cierre_anulacion_id = ?", "sucursal_id = (SELECT sucursal_id FROM cierres_caja WHERE id = ?)", id, id, id);
    }

    private List<MetodoCaja> metodos(String cuenta, String devuelve, String ademas, Object... datos) {
        Map<String, MetodoCaja> porMetodo = new LinkedHashMap<>();
        METODOS.forEach(metodo -> porMetodo.put(metodo, new MetodoCaja(metodo, CERO, CERO, CERO, CERO)));
        // Los datos de las condiciones van una sola vez: cada registro se clasifica antes de sumar.
        jdbc.query("""
                SELECT metodo, SUM(monto) FILTER (WHERE entra AND NOT es_gasto) AS ingresos,
                       SUM(monto) FILTER (WHERE entra AND es_gasto) AS gastos,
                       SUM(CASE WHEN es_gasto THEN -monto ELSE monto END) FILTER (WHERE sale) AS devuelto
                  FROM (SELECT COALESCE((ARRAY['Efectivo', 'Tarjeta', 'Transferencia'])[
                                   ARRAY_POSITION(ARRAY['efectivo', 'tarjeta', 'transferencia'], LOWER(TRIM(metodo)))], 'Otros') AS metodo,
                               es_gasto, monto, (%s) AS entra, (%s) AS sale
                          FROM %s WHERE %s) x
                 WHERE entra OR sale GROUP BY metodo""".formatted(cuenta, devuelve, REGISTROS, ademas), rs -> {
            BigDecimal ingresos = valor(rs.getBigDecimal("ingresos"));
            BigDecimal gastos = valor(rs.getBigDecimal("gastos"));
            BigDecimal devuelto = valor(rs.getBigDecimal("devuelto"));
            porMetodo.put(rs.getString("metodo"), new MetodoCaja(rs.getString("metodo"), ingresos, gastos, devuelto,
                    ingresos.subtract(gastos).subtract(devuelto)));
        }, datos);
        return new ArrayList<>(porMetodo.values());
    }

    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2);

    private static BigDecimal valor(BigDecimal monto) {
        return monto == null ? CERO : monto;
    }

    private static BigDecimal neto(List<MetodoCaja> metodos) {
        return metodos.stream().map(MetodoCaja::neto).reduce(CERO, BigDecimal::add);
    }

    private static BigDecimal monto(BigDecimal valor, String error) {
        if (valor == null || valor.signum() < 0 || valor.compareTo(MAXIMO) > 0) {
            throw new ReglaNegocioException(error);
        }
        return valor.setScale(2, RoundingMode.HALF_UP);
    }

    /** Desde cuándo cuenta la caja: el primer cierre de la sucursal o, si no hay, hoy. Lo de antes no se le carga a nadie. */
    private LocalDateTime primerDia(UUID sucursalId) {
        LocalDateTime primero = jdbc.queryForObject("SELECT MIN(desde) FROM cierres_caja WHERE sucursal_id = ?", LocalDateTime.class, sucursalId);
        return primero != null ? primero : FechaNegocio.inicioEnServidor(FechaNegocio.hoy());
    }

    /** La sucursal pedida; sin pedir ninguna, la de quien pregunta, la principal o la única. */
    private Sucursal elegir(UUID pedida, Authentication auth) {
        Optional<UUID> suya = alcanceSucursal.sucursalRestringida(usuario(auth));
        UUID id = pedida != null ? pedida : suya.orElse(null);
        if (id != null) {
            Sucursal sucursal = sucursalRepository.findById(id)
                    .orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada"));
            if (suya.isPresent() && !suya.get().equals(id)) {
                throw new AccesoDenegadoException("Esa caja es de otra sucursal.");
            }
            return sucursal;
        }
        List<Sucursal> todas = sucursalRepository.findAll();
        return todas.stream().filter(s -> s.isPrincipal() || todas.size() == 1).findFirst()
                .orElseThrow(() -> new ReglaNegocioException("Elige la sucursal de la caja."));
    }

    private Usuario usuario(Authentication auth) {
        return usuarioRepository.findByEmailIgnoreCase(auth.getName()).orElse(null);
    }
}
