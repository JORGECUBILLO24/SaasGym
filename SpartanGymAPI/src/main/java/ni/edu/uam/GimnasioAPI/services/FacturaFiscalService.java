package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.FiscalDtos.*;
import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.Actor;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import ni.edu.uam.GimnasioAPI.security.CambiosDePeticion;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Facturas con numeración autorizada: seguida, sin huecos ni repetidos. Qué exige la ley lo dice el contador
 * del gimnasio; por eso no se emite ninguna hasta que alguien confirme que él revisó los datos.
 */
@Service
@RequiredArgsConstructor
public class FacturaFiscalService {

    /** Desde cuántas facturas, o a cuántos días, se avisa de que se acaba la autorización. */
    private static final int POCAS = 50;
    private static final int DIAS_DE_AVISO = 30;
    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final TypeReference<List<Linea>> LINEAS = new TypeReference<>() {
    };

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final ConfiguracionAppService configuracion;
    private final AlcanceSucursal alcance;
    private final UsuarioRepository usuarios;

    /** Lo que se va a facturar, venga de una membresía o de una venta. */
    private record Cobro(UUID pagoId, UUID ventaId, UUID sucursalId, String referencia, String estado, String metodo, String cliente,
                         String identificacion, BigDecimal subtotal, BigDecimal impuesto, BigDecimal total, List<Linea> lineas) {
        boolean cobrado() {
            return "Confirmado".equalsIgnoreCase(estado) || "Completada".equalsIgnoreCase(estado);
        }
    }

    @Transactional(readOnly = true)
    public Facturacion facturacion() {
        return new Facturacion(datos(), series(null), tasaGuardada());
    }

    private DatosFiscales datos() {
        return jdbc.query("SELECT * FROM datos_fiscales WHERE gimnasio_id = ?", (rs, i) -> new DatosFiscales(
                rs.getString("razon_social"), rs.getString("identificacion"), rs.getString("direccion"), rs.getString("telefono"),
                rs.getString("nombre_impuesto"), rs.getString("leyenda"), rs.getString("contador"),
                rs.getObject("revisado_en", OffsetDateTime.class), rs.getString("revisado_por")), gimnasio()).stream().findFirst().orElse(null);
    }

    /** Una por sucursal; las que no tienen numeración vienen sin números. */
    private List<Serie> series(UUID sucursal) {
        return jdbc.query("SELECT s.id AS sucursal, s.nombre, f.* FROM sucursales s LEFT JOIN series_fiscales f ON f.sucursal_id = s.id "
                + "WHERE s.gimnasio_id = ? AND (?::uuid IS NULL OR s.id = ?) ORDER BY s.principal DESC, s.nombre", (rs, i) -> {
            LocalDate vence = rs.getObject("vence", LocalDate.class);
            Long hasta = rs.getObject("hasta", Long.class);
            Long siguiente = rs.getObject("siguiente", Long.class);
            long quedan = hasta == null ? 0 : hasta - siguiente + 1;
            return new Serie(rs.getObject("sucursal", UUID.class), rs.getString("nombre"), rs.getString("serie"), rs.getString("autorizacion"),
                    rs.getObject("desde", Long.class), hasta, siguiente, vence, quedan, aviso(hasta != null, quedan, vence));
        }, gimnasio(), sucursal, sucursal);
    }

    private static String aviso(boolean hay, long quedan, LocalDate vence) {
        String impide = impide(hay, quedan, vence);
        if (impide != null) {
            return impide;
        }
        if (quedan <= POCAS) {
            return "Quedan " + quedan + " facturas. Pide otra autorización.";
        }
        return vence != null && !vence.isAfter(FechaNegocio.hoy().plusDays(DIAS_DE_AVISO)) ? "La autorización vence el " + vence + "." : null;
    }

    private static String impide(boolean hay, long quedan, LocalDate vence) {
        if (!hay) {
            return "Esta sucursal no tiene numeración.";
        }
        if (quedan <= 0) {
            return "Se acabaron los números autorizados.";
        }
        return vence != null && vence.isBefore(FechaNegocio.hoy()) ? "La autorización venció el " + vence + "." : null;
    }

    /** Cambiar cualquier dato pide confirmar otra vez: lo que revisó el contador fue lo anterior. */
    @Transactional
    public Facturacion guardarDatos(DatosFiscalesRequest datos) {
        boolean revisado = Boolean.TRUE.equals(datos.revisado());
        String contador = opcional(datos.contador(), 120, "El nombre del contador");
        if (revisado && contador == null) {
            throw new ReglaNegocioException("Escribe el nombre del contador que revisó los datos.");
        }
        // Sin guardarlo, la pantalla propone uno pero se cobra con 0 %: la factura saldría sin impuesto.
        if (revisado && tasaGuardada() == null) {
            throw new ReglaNegocioException("Guarda primero el impuesto en Configuración, en Gimnasio y marca. Si no cobras, pon 0.");
        }
        String quien = revisado ? Actor.correo() : null;
        jdbc.update("""
                INSERT INTO datos_fiscales (gimnasio_id, razon_social, identificacion, direccion, telefono, nombre_impuesto, leyenda, contador, revisado_en, revisado_por)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, CASE WHEN ? THEN now() END, ?)
                ON CONFLICT (gimnasio_id) DO UPDATE SET razon_social = EXCLUDED.razon_social, identificacion = EXCLUDED.identificacion,
                    direccion = EXCLUDED.direccion, telefono = EXCLUDED.telefono, nombre_impuesto = EXCLUDED.nombre_impuesto,
                    leyenda = EXCLUDED.leyenda, contador = EXCLUDED.contador, revisado_en = EXCLUDED.revisado_en, revisado_por = EXCLUDED.revisado_por""",
                gimnasio(), obligatorio(datos.razonSocial(), 150, "La razón social"), obligatorio(datos.identificacion(), 40, "El RUC o cédula"),
                obligatorio(datos.direccion(), 250, "La dirección"), opcional(datos.telefono(), 40, "El teléfono"),
                obligatorio(datos.nombreImpuesto(), 20, "El nombre del impuesto"), opcional(datos.leyenda(), 500, "La leyenda"),
                contador, revisado, quien);
        CambiosDePeticion.anotarSobre(revisado ? "Revisados por " + contador : "Sin confirmar");
        return facturacion();
    }

    @Transactional
    public Facturacion guardarSerie(UUID sucursalId, SerieRequest datos) {
        Serie actual = serieDe(sucursalId);
        // Espera a la factura que se esté emitiendo antes de mirar qué números van usados.
        jdbc.queryForList("SELECT id FROM series_fiscales WHERE gimnasio_id = ? ORDER BY id FOR UPDATE", gimnasio());
        String serie = datos.serie() == null ? "" : datos.serie().trim();
        if (serie.length() > 10) {
            throw new ReglaNegocioException("La serie lleva hasta 10 letras.");
        }
        String autorizacion = obligatorio(datos.autorizacion(), 80, "El número de autorización");
        long desde = datos.desde() == null ? 0 : datos.desde();
        long hasta = datos.hasta() == null ? 0 : datos.hasta();
        long siguiente = datos.siguiente() == null ? desde : datos.siguiente();
        if (desde < 1 || hasta < desde || hasta > 999_999_999_999L) {
            throw new ReglaNegocioException("El rango empieza en 1 o más y termina después de donde empieza.");
        }
        if (siguiente < desde || siguiente > hasta + 1) {
            throw new ReglaNegocioException("El número siguiente tiene que estar dentro del rango.");
        }
        if (datos.vence() != null && datos.vence().isBefore(FechaNegocio.hoy())) {
            throw new ReglaNegocioException("Esa autorización ya venció.");
        }
        Long ultimo = jdbc.queryForObject("SELECT MAX(numero) FROM facturas_fiscales WHERE gimnasio_id = ? AND serie = ? AND autorizacion = ? "
                + "AND numero BETWEEN ? AND ?", Long.class, gimnasio(), serie, autorizacion, desde, hasta);
        if (ultimo != null && siguiente <= ultimo) {
            throw new ConflictoException("Ya se emitió la " + numero(serie, ultimo) + ". El siguiente número va después.");
        }
        String otra = jdbc.queryForList("SELECT s.nombre FROM series_fiscales f JOIN sucursales s ON s.id = f.sucursal_id WHERE f.gimnasio_id = ? "
                        + "AND f.sucursal_id <> ? AND f.serie = ? AND f.autorizacion = ? AND f.desde <= ? AND f.hasta >= ?", String.class,
                gimnasio(), sucursalId, serie, autorizacion, hasta, desde).stream().findFirst().orElse(null);
        if (otra != null) {
            throw new ConflictoException("La sucursal " + otra + " ya usa números de ese rango.");
        }
        jdbc.update("""
                INSERT INTO series_fiscales (gimnasio_id, sucursal_id, serie, autorizacion, desde, hasta, siguiente, vence) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (sucursal_id) DO UPDATE SET serie = EXCLUDED.serie, autorizacion = EXCLUDED.autorizacion, desde = EXCLUDED.desde,
                    hasta = EXCLUDED.hasta, siguiente = EXCLUDED.siguiente, vence = EXCLUDED.vence""",
                gimnasio(), sucursalId, serie, autorizacion, desde, hasta, siguiente, datos.vence());
        CambiosDePeticion.anotarSobre(actual.sucursal());
        CambiosDePeticion.anotar("Rango", actual.desde() == null ? null : actual.desde() + " a " + actual.hasta(), desde + " a " + hasta);
        CambiosDePeticion.anotar("Siguiente", actual.siguiente() == null ? null : actual.siguiente().toString(), String.valueOf(siguiente));
        return facturacion();
    }

    @Transactional(readOnly = true)
    public CobroPorFacturar revisar(UUID pagoId, UUID ventaId) {
        Cobro cobro = buscar(pagoId, ventaId, false);
        Factura factura = vigente(cobro);
        String motivo = factura != null ? null : porQueNo(cobro);
        return new CobroPorFacturar(motivo == null, motivo, cobro.cliente(), cobro.identificacion(), factura);
    }

    @Transactional(readOnly = true)
    public boolean activa() {
        DatosFiscales datos = datos();
        return datos != null && datos.revisadoEn() != null;
    }

    private String porQueNo(Cobro cobro) {
        if (!activa()) {
            return "La facturación fiscal no está activa. Se activa en Configuración, cuando el contador revise los datos.";
        }
        if (!cobro.cobrado()) {
            return "Solo se factura un cobro vigente.";
        }
        Serie serie = serieDe(cobro.sucursalId());
        return impide(serie.hasta() != null, serie.quedan(), serie.vence());
    }

    /** Pedirla dos veces devuelve la misma. */
    @Transactional
    public Factura emitir(EmitirRequest datos) {
        // Bloquea el cobro: así no se anula mientras se factura ni salen dos facturas.
        Cobro cobro = buscar(datos.pagoId(), datos.ventaId(), true);
        Factura ya = vigente(cobro);
        if (ya != null) {
            return ya;
        }
        // Y la numeración, hasta guardar la factura: si algo falla, el número no se pierde.
        jdbc.queryForList("SELECT id FROM series_fiscales WHERE sucursal_id = ? FOR UPDATE", cobro.sucursalId());
        String motivo = porQueNo(cobro);
        if (motivo != null) {
            throw new ConflictoException(motivo);
        }
        Serie serie = serieDe(cobro.sucursalId());
        DatosFiscales d = datos();
        Emisor emisor = new Emisor(d.razonSocial(), d.identificacion(), d.direccion(), d.telefono(), d.nombreImpuesto(), d.leyenda(),
                serie.sucursal(), serie.desde(), serie.hasta(), serie.vence());
        String cliente = opcional(datos.cliente(), 150, "El nombre del cliente");
        UUID id;
        try {
            id = jdbc.queryForObject("""
                    INSERT INTO facturas_fiscales (gimnasio_id, sucursal_id, serie, numero, autorizacion, pago_id, venta_id, referencia, emisor, cliente,
                        cliente_identificacion, lineas, subtotal, impuesto, total, moneda, metodo_pago, emitida_por)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) RETURNING id""", UUID.class,
                    gimnasio(), cobro.sucursalId(), serie.serie(), serie.siguiente(), serie.autorizacion(), cobro.pagoId(), cobro.ventaId(),
                    cobro.referencia(), json.writeValueAsString(emisor), cliente == null ? cobro.cliente() : cliente,
                    opcional(datos.clienteIdentificacion(), 40, "La cédula o RUC del cliente"), json.writeValueAsString(cobro.lineas()),
                    cobro.subtotal(), cobro.impuesto(), cobro.total(), configuracion.monedaActual(), cobro.metodo(), Actor.correo());
        } catch (DuplicateKeyException e) {
            throw new ConflictoException("Ese número de factura ya se usó. Revisa la numeración de la sucursal.");
        }
        jdbc.update("UPDATE series_fiscales SET siguiente = siguiente + 1 WHERE sucursal_id = ?", cobro.sucursalId());
        Factura factura = exigir(id);
        anotar(factura);
        return factura;
    }

    @Transactional(readOnly = true)
    public Factura ver(UUID id) {
        Factura factura = exigir(id);
        exigirAlcance(factura.sucursalId());
        return factura;
    }

    /** Las del tramo, la más reciente primero. */
    @Transactional(readOnly = true)
    public List<Factura> listar(LocalDate desde, LocalDate hasta) {
        if (hasta.isBefore(desde) || desde.plusDays(366).isBefore(hasta)) {
            throw new ReglaNegocioException("Elige un tramo de hasta un año.");
        }
        UUID soloEsta = alcance.sucursalRestringida(usuario()).orElse(null);
        return jdbc.query("SELECT * FROM facturas_fiscales WHERE gimnasio_id = ? AND emitida_en >= ? AND emitida_en < ? "
                        + "AND (?::uuid IS NULL OR sucursal_id = ?) ORDER BY emitida_en DESC, numero DESC LIMIT 2000", this::factura, gimnasio(),
                desde.atStartOfDay(FechaNegocio.zona()).toOffsetDateTime(), hasta.plusDays(1).atStartOfDay(FechaNegocio.zona()).toOffsetDateTime(),
                soloEsta, soloEsta);
    }

    /** Por un dato mal puesto: el cobro sigue y se puede facturar otra vez, con otro número. */
    @Transactional
    public Factura anular(UUID id, String motivo) {
        String limpio = AnulacionService.motivoValido(motivo);
        exigir(id);
        if (jdbc.update("UPDATE facturas_fiscales SET anulada_en = now(), anulada_por = ?, anulada_motivo = ? WHERE id = ? AND gimnasio_id = ? AND anulada_en IS NULL",
                Actor.correo(), limpio, id, gimnasio()) == 0) {
            throw new ConflictoException("Esa factura ya está anulada.");
        }
        Factura factura = exigir(id);
        anotar(factura);
        CambiosDePeticion.anotar("Motivo", null, limpio);
        return factura;
    }

    /** Al anular un cobro se anula su factura. Su número queda usado. */
    void anularDe(UUID pagoId, UUID ventaId, String motivo) {
        jdbc.update("UPDATE facturas_fiscales SET anulada_en = now(), anulada_por = ?, anulada_motivo = ? "
                + "WHERE gimnasio_id = ? AND (pago_id = ? OR venta_id = ?) AND anulada_en IS NULL", Actor.correo(), motivo, gimnasio(), pagoId, ventaId);
    }

    private Factura vigente(Cobro cobro) {
        return jdbc.query("SELECT * FROM facturas_fiscales WHERE gimnasio_id = ? AND (pago_id = ? OR venta_id = ?) AND anulada_en IS NULL",
                this::factura, gimnasio(), cobro.pagoId(), cobro.ventaId()).stream().findFirst().orElse(null);
    }

    private Factura exigir(UUID id) {
        return jdbc.query("SELECT * FROM facturas_fiscales WHERE gimnasio_id = ? AND id = ?", this::factura, gimnasio(), id)
                .stream().findFirst().orElseThrow(() -> new RecursoNoEncontradoException("Factura no encontrada"));
    }

    private Factura factura(ResultSet rs, int i) throws SQLException {
        return new Factura(rs.getObject("id", UUID.class), rs.getString("serie"), rs.getLong("numero"), rs.getString("autorizacion"),
                rs.getObject("pago_id", UUID.class), rs.getObject("venta_id", UUID.class), rs.getString("referencia"), rs.getObject("sucursal_id", UUID.class),
                json.readValue(rs.getString("emisor"), Emisor.class), rs.getString("cliente"), rs.getString("cliente_identificacion"),
                json.readValue(rs.getString("lineas"), LINEAS), rs.getBigDecimal("subtotal"), rs.getBigDecimal("impuesto"), rs.getBigDecimal("total"),
                rs.getString("moneda"), rs.getString("metodo_pago"), enElGimnasio(rs, "emitida_en"), rs.getString("emitida_por"),
                enElGimnasio(rs, "anulada_en"), rs.getString("anulada_por"), rs.getString("anulada_motivo"));
    }

    private static OffsetDateTime enElGimnasio(ResultSet rs, String columna) throws SQLException {
        OffsetDateTime momento = rs.getObject(columna, OffsetDateTime.class);
        return momento == null ? null : momento.atZoneSameInstant(FechaNegocio.zona()).toOffsetDateTime();
    }

    private Cobro buscar(UUID pagoId, UUID ventaId, boolean bloquear) {
        if ((pagoId == null) == (ventaId == null)) {
            throw new ReglaNegocioException("Di qué cobro se factura.");
        }
        Cobro cobro = pagoId != null ? dePago(pagoId, bloquear) : deVenta(ventaId, bloquear);
        exigirAlcance(cobro.sucursalId());
        return cobro;
    }

    private Cobro dePago(UUID id, boolean bloquear) {
        // El precio de la membresía ya trae el impuesto, igual que en su recibo.
        BigDecimal factor = BigDecimal.ONE.add(tasa().divide(CIEN, 6, RoundingMode.HALF_UP));
        return jdbc.query("""
                SELECT p.*, COALESCE(p.sucursal_id, s.sucursal_id, (SELECT x.id FROM sucursales x WHERE x.gimnasio_id = p.gimnasio_id ORDER BY x.principal DESC LIMIT 1)) AS donde,
                       s.nombres || ' ' || s.apellidos AS cliente, s.cedula,
                       (SELECT t.nombre FROM membresias_socio m JOIN tipos_membresia t ON t.id = m.tipo_membresia_id WHERE m.pago_id = p.id LIMIT 1) AS plan
                  FROM pagos p JOIN socios s ON s.usuario_id = p.socio_id WHERE p.id = ? AND p.gimnasio_id = ?""" + (bloquear ? " FOR UPDATE OF p" : ""),
                (rs, i) -> {
                    BigDecimal total = rs.getBigDecimal("monto").setScale(2, RoundingMode.HALF_UP);
                    BigDecimal subtotal = total.divide(factor, 2, RoundingMode.HALF_UP);
                    String plan = rs.getString("plan");
                    return new Cobro(id, null, rs.getObject("donde", UUID.class), rs.getString("numero_factura"), rs.getString("estado"),
                            rs.getString("metodo_pago"), rs.getString("cliente"), rs.getString("cedula"), subtotal, total.subtract(subtotal), total,
                            List.of(new Linea(plan == null ? "Membresía" : "Membresía " + plan, 1, subtotal, subtotal)));
                }, id, gimnasio()).stream().findFirst().orElseThrow(() -> new RecursoNoEncontradoException("Pago no encontrado"));
    }

    private Cobro deVenta(UUID id, boolean bloquear) {
        Cobro venta = jdbc.query("SELECT * FROM ventas_productos WHERE id = ? AND gimnasio_id = ?" + (bloquear ? " FOR UPDATE" : ""),
                (rs, i) -> new Cobro(null, id, rs.getObject("sucursal_id", UUID.class), rs.getString("numero_factura"), rs.getString("estado"),
                        rs.getString("metodo_pago"), rs.getString("cliente_nombre"), rs.getString("cliente_documento"),
                        rs.getBigDecimal("subtotal"), rs.getBigDecimal("impuesto"), rs.getBigDecimal("total"), List.of()), id, gimnasio())
                .stream().findFirst().orElseThrow(() -> new RecursoNoEncontradoException("Venta no encontrada"));
        List<Linea> lineas = jdbc.query("SELECT * FROM detalle_ventas_productos WHERE venta_id = ? AND gimnasio_id = ? ORDER BY producto_nombre",
                (rs, i) -> new Linea(rs.getString("producto_nombre"), rs.getInt("cantidad"), rs.getBigDecimal("precio_unitario"),
                        rs.getBigDecimal("total_linea")), id, gimnasio());
        return new Cobro(null, id, venta.sucursalId(), venta.referencia(), venta.estado(), venta.metodo(), venta.cliente(), venta.identificacion(),
                venta.subtotal(), venta.impuesto(), venta.total(), lineas);
    }

    private Serie serieDe(UUID sucursalId) {
        return (sucursalId == null ? List.<Serie>of() : series(sucursalId)).stream().findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada"));
    }

    private void exigirAlcance(UUID sucursalId) {
        if (!alcance.alcanza(usuario(), sucursalId)) {
            throw new AccesoDenegadoException("Eso es de otra sucursal.");
        }
    }

    private ni.edu.uam.GimnasioAPI.models.Usuario usuario() {
        return usuarios.findByEmailIgnoreCase(Actor.correo()).orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado"));
    }

    private static void anotar(Factura factura) {
        CambiosDePeticion.anotarSobre(numero(factura.serie(), factura.numero()) + " de " + factura.cliente());
    }

    private static String numero(String serie, long numero) {
        return "factura " + (serie.isEmpty() ? "" : serie + "-") + numero;
    }

    private BigDecimal tasa() {
        BigDecimal guardada = tasaGuardada();
        return guardada == null ? BigDecimal.ZERO : guardada;
    }

    /** null si no hay o no es un número, que es cuando se cobra sin impuesto. */
    private BigDecimal tasaGuardada() {
        try {
            Object valor = configuracion.obtener().get("taxRate");
            return valor == null ? null : new BigDecimal(valor.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static UUID gimnasio() {
        return TenantContext.requireTenantId();
    }

    private static String obligatorio(String texto, int maximo, String que) {
        String limpio = opcional(texto, maximo, que);
        if (limpio == null) {
            throw new ReglaNegocioException(que + " es obligatorio.");
        }
        return limpio;
    }

    private static String opcional(String texto, int maximo, String que) {
        String limpio = texto == null ? "" : texto.trim();
        if (limpio.length() > maximo) {
            throw new ReglaNegocioException(que + " lleva hasta " + maximo + " letras.");
        }
        return limpio.isEmpty() ? null : limpio;
    }
}
