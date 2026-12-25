package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ImportacionDtos.FilaSocio;
import ni.edu.uam.GimnasioAPI.dto.ImportacionDtos.Importacion;
import ni.edu.uam.GimnasioAPI.dto.ImportacionDtos.ImportarRequest;
import ni.edu.uam.GimnasioAPI.dto.ImportacionDtos.Problema;
import ni.edu.uam.GimnasioAPI.dto.ImportacionDtos.Revision;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.LimiteDelPlanException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.security.Actor;
import ni.edu.uam.GimnasioAPI.security.CambiosDePeticion;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Pasa al sistema los socios que el gimnasio ya tenía. Entran sin cobro (se pagó antes) y sin correo: se les
 * avisa cuando administración decide invitarlos. Las filas con problemas no entran y vuelven con su motivo.
 */
@Service
@RequiredArgsConstructor
public class ImportacionSociosService {

    static final int MAXIMO_FILAS = 2000;
    private static final DateTimeFormatter DIA_MES_ANIO =
            DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT);

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final LimitesPlanService limitesPlan;
    private final NotificacionService notificacionService;

    private record Plan(int id, int dias) {
    }

    private record Nuevo(UUID id, String nombres, String apellidos, String cedula, String correo, String telefono,
                         UUID sucursalId, Plan plan, LocalDate vence) {
        boolean vigente(LocalDate hoy) {
            return plan != null && !vence.isBefore(hoy);
        }
    }

    private record Lectura(List<Nuevo> entran, List<Problema> problemas) {
    }

    @Transactional
    public Revision revisar(ImportarRequest pedido) {
        LocalDate hoy = FechaNegocio.hoy();
        Lectura lectura = leer(pedido);
        int conPlan = (int) lectura.entran().stream().filter(nuevo -> nuevo.plan() != null).count();
        return new Revision(lectura.entran().size(), conPlan - vigentes(lectura.entran(), hoy),
                lectura.entran().size() - conPlan, lectura.problemas(),
                limitesPlan.faltaLugarParaSocios(vigentes(lectura.entran(), hoy)).orElse(null));
    }

    @Transactional
    public Importacion importar(ImportarRequest pedido) {
        UUID gimnasio = TenantContext.requireTenantId();
        LocalDate hoy = FechaNegocio.hoy();
        List<Nuevo> nuevos = leer(pedido).entran();
        if (nuevos.isEmpty()) {
            throw new ReglaNegocioException("Ninguna fila se puede importar. Corrige el archivo y vuelve a intentarlo.");
        }
        limitesPlan.faltaLugarParaSocios(vigentes(nuevos, hoy)).ifPresent(motivo -> {
            throw new LimiteDelPlanException(motivo);
        });

        UUID id = UUID.randomUUID();
        String archivo = pedido.archivo() == null || pedido.archivo().isBlank() ? null : pedido.archivo().trim();
        CambiosDePeticion.anotarSobre(pedido.archivo());
        jdbc.update("INSERT INTO socio_importaciones (id, gimnasio_id, archivo, importados, creada_por) VALUES (?, ?, ?, ?, ?)",
                id, gimnasio, archivo != null && archivo.length() > 150 ? archivo.substring(0, 150) : archivo, nuevos.size(), Actor.correo());
        Integer rol = jdbc.queryForObject("SELECT id FROM roles WHERE nombre = 'ROLE_SOCIO'", Integer.class);
        // Nadie conoce esta contraseña, tampoco nosotros: cada socio pone la suya con «olvidé mi contraseña».
        String clave = passwordEncoder.encode(UUID.randomUUID().toString());
        jdbc.batchUpdate("INSERT INTO usuarios (id, gimnasio_id, email, password_hash, rol_id, activo, correo_verificado, debe_cambiar_password) "
                + "VALUES (?, ?, ?, ?, ?, TRUE, TRUE, TRUE)", nuevos, 200, (fila, nuevo) -> {
            fila.setObject(1, nuevo.id());
            fila.setObject(2, gimnasio);
            fila.setString(3, nuevo.correo());
            fila.setString(4, clave);
            fila.setInt(5, rol);
        });
        jdbc.batchUpdate("INSERT INTO socios (usuario_id, gimnasio_id, nombres, apellidos, telefono, cedula, sucursal_id, estado_acceso, importacion_id) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)", nuevos, 200, (fila, nuevo) -> {
            fila.setObject(1, nuevo.id());
            fila.setObject(2, gimnasio);
            fila.setString(3, nuevo.nombres());
            fila.setString(4, nuevo.apellidos());
            fila.setString(5, nuevo.telefono());
            fila.setString(6, nuevo.cedula());
            fila.setObject(7, nuevo.sucursalId());
            fila.setString(8, nuevo.vigente(hoy) ? "Activo" : "Inactivo");
            fila.setObject(9, id);
        });
        jdbc.batchUpdate("INSERT INTO membresias_socio (id, gimnasio_id, socio_id, tipo_membresia_id, fecha_inicio, fecha_vencimiento, estado) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?)", nuevos.stream().filter(nuevo -> nuevo.plan() != null).toList(), 200, (fila, nuevo) -> {
            LocalDate inicio = nuevo.vence().minusDays(nuevo.plan().dias());
            fila.setObject(1, UUID.randomUUID());
            fila.setObject(2, gimnasio);
            fila.setObject(3, nuevo.id());
            fila.setInt(4, nuevo.plan().id());
            fila.setObject(5, inicio.isAfter(hoy) ? hoy : inicio);
            fila.setObject(6, nuevo.vence());
            fila.setString(7, nuevo.vigente(hoy) ? "Activa" : "Vencida");
        });
        return buscar(id, gimnasio);
    }

    @Transactional(readOnly = true)
    public List<Importacion> listar() {
        return consultar("i.gimnasio_id = ? ORDER BY i.creada_en DESC LIMIT 20", TenantContext.requireTenantId());
    }

    @Transactional
    public Importacion deshacer(UUID id) {
        UUID gimnasio = TenantContext.requireTenantId();
        Importacion importacion = bloquear(id, gimnasio);
        if (importacion.deshechaEn() != null) {
            throw new ConflictoException("Esta importación ya se deshizo.");
        }
        if (!importacion.sePuedeDeshacer()) {
            throw new ConflictoException("Ya no se puede deshacer: pasaron 24 horas, los invitaste o alguno de estos socios ya usó el sistema.");
        }
        jdbc.update("DELETE FROM usuarios WHERE gimnasio_id = ? AND id IN (SELECT usuario_id FROM socios WHERE importacion_id = ?)", gimnasio, id);
        jdbc.update("UPDATE socio_importaciones SET deshecha_en = now() WHERE id = ?", id);
        return buscar(id, gimnasio);
    }

    /** Les escribe a todos los de la importación para que pongan su contraseña y entren a la app. */
    @Transactional
    public Importacion invitar(UUID id) {
        UUID gimnasio = TenantContext.requireTenantId();
        Importacion importacion = bloquear(id, gimnasio);
        if (importacion.deshechaEn() != null || importacion.invitadosEn() != null) {
            throw new ConflictoException(importacion.deshechaEn() != null ? "Esta importación se deshizo." : "Ya invitaste a estos socios.");
        }
        if (!notificacionService.correoConfigurado()) {
            throw new ConflictoException("El envío de correos no está configurado. Pide ayuda a soporte.");
        }
        List<String> correos = jdbc.queryForList("SELECT u.email FROM socios s JOIN usuarios u ON u.id = s.usuario_id "
                + "WHERE s.importacion_id = ? AND s.gimnasio_id = ? AND u.activo", String.class, id, gimnasio);
        jdbc.update("UPDATE socio_importaciones SET invitados_en = now() WHERE id = ?", id);
        notificacionService.enviarInvitacionSocios(gimnasio, correos);
        return buscar(id, gimnasio);
    }

    private static int vigentes(List<Nuevo> nuevos, LocalDate hoy) {
        return (int) nuevos.stream().filter(nuevo -> nuevo.vigente(hoy)).count();
    }

    private Lectura leer(ImportarRequest pedido) {
        List<FilaSocio> filas = pedido == null || pedido.filas() == null ? List.of() : pedido.filas();
        if (filas.isEmpty()) {
            throw new ReglaNegocioException("El archivo no tiene socios.");
        }
        if (filas.size() > MAXIMO_FILAS) {
            throw new ReglaNegocioException("El archivo tiene más de " + MAXIMO_FILAS + " socios. Divídelo en partes.");
        }
        UUID gimnasio = TenantContext.requireTenantId();
        Map<String, Plan> planes = new HashMap<>();
        jdbc.query("SELECT id, nombre, duracion_dias FROM tipos_membresia WHERE gimnasio_id = ?", fila -> {
            planes.put(clave(fila.getString("nombre")), new Plan(fila.getInt("id"), fila.getInt("duracion_dias")));
        }, gimnasio);
        Map<String, UUID> sucursales = new HashMap<>();
        UUID[] principal = new UUID[1];
        jdbc.query("SELECT id, nombre FROM sucursales WHERE gimnasio_id = ? ORDER BY principal DESC, nombre", fila -> {
            UUID sucursal = fila.getObject("id", UUID.class);
            principal[0] = principal[0] == null ? sucursal : principal[0];
            sucursales.putIfAbsent(clave(fila.getString("nombre")), sucursal);
        }, gimnasio);
        Set<String> cedulas = new HashSet<>(jdbc.queryForList(
                "SELECT cedula FROM socios WHERE gimnasio_id = ? AND cedula IS NOT NULL", String.class, gimnasio));
        String[] correos = filas.stream().map(fila -> clave(fila == null ? null : fila.correo())).toArray(String[]::new);
        Set<String> enUso = new HashSet<>(jdbc.query(conexion -> {
            var consulta = conexion.prepareStatement("SELECT lower(email) FROM usuarios WHERE lower(email) = ANY (?)");
            consulta.setArray(1, conexion.createArrayOf("text", correos));
            return consulta;
        }, (fila, numero) -> fila.getString(1)));

        List<Nuevo> entran = new ArrayList<>();
        List<Problema> problemas = new ArrayList<>();
        Set<String> cedulasDelArchivo = new HashSet<>();
        Set<String> correosDelArchivo = new HashSet<>();
        for (int i = 0; i < filas.size(); i++) {
            try {
                Nuevo nuevo = leer(filas.get(i), planes, sucursales, principal[0]);
                rechazarSi(cedulas.contains(nuevo.cedula()), "Ya hay un socio con esa cédula.");
                rechazarSi(cedulasDelArchivo.contains(nuevo.cedula()), "La cédula está repetida en el archivo.");
                rechazarSi(enUso.contains(nuevo.correo()), "Ese correo ya está en uso.");
                rechazarSi(correosDelArchivo.contains(nuevo.correo()), "El correo está repetido en el archivo.");
                cedulasDelArchivo.add(nuevo.cedula());
                correosDelArchivo.add(nuevo.correo());
                entran.add(nuevo);
            } catch (ReglaNegocioException e) {
                problemas.add(new Problema(i + 1, e.getMessage()));
            }
        }
        return new Lectura(entran, problemas);
    }

    private static Nuevo leer(FilaSocio fila, Map<String, Plan> planes, Map<String, UUID> sucursales, UUID principal) {
        rechazarSi(fila == null, "La fila está vacía.");
        String nombres = ValidacionCuenta.opcional(ValidacionCuenta.requerido(fila.nombres(), "nombres"), "nombres", 100);
        String apellidos = ValidacionCuenta.opcional(ValidacionCuenta.requerido(fila.apellidos(), "apellidos"), "apellidos", 100);
        String cedula = ValidacionCuenta.cedula(ValidacionCuenta.requerido(fila.cedula(), "cédula"));
        String correo = ValidacionCuenta.email(fila.correo());
        String telefono = ValidacionCuenta.telefono(fila.telefono());
        UUID sucursal = principal;
        if (!clave(fila.sucursal()).isEmpty()) {
            sucursal = sucursales.get(clave(fila.sucursal()));
            rechazarSi(sucursal == null, "No tienes una sucursal «" + fila.sucursal().trim() + "».");
        }
        Plan plan = null;
        LocalDate vence = fecha(fila.vence());
        if (!clave(fila.plan()).isEmpty()) {
            plan = planes.get(clave(fila.plan()));
            rechazarSi(plan == null, "No tienes un plan «" + fila.plan().trim() + "». Créalo en Membresías o corrige el nombre.");
            rechazarSi(vence == null, "Falta la fecha en que vence su membresía.");
            rechazarSi(vence.isAfter(FechaNegocio.hoy().plusYears(5)), "La fecha en que vence está demasiado lejos.");
        }
        rechazarSi(plan == null && vence != null, "Tiene fecha de vencimiento, pero falta el plan.");
        return new Nuevo(UUID.randomUUID(), nombres, apellidos, cedula, correo, telefono, sucursal, plan, vence);
    }

    private static LocalDate fecha(String valor) {
        String limpio = valor == null ? "" : valor.trim();
        if (limpio.isEmpty()) {
            return null;
        }
        try {
            return limpio.contains("/") ? LocalDate.parse(limpio, DIA_MES_ANIO) : LocalDate.parse(limpio);
        } catch (DateTimeParseException e) {
            throw new ReglaNegocioException("La fecha «" + limpio + "» no se entiende. Escríbela como 31/12/2026.");
        }
    }

    private static void rechazarSi(boolean pasa, String motivo) {
        if (pasa) {
            throw new ReglaNegocioException(motivo);
        }
    }

    private static String clave(String texto) {
        return texto == null ? "" : texto.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private Importacion bloquear(UUID id, UUID gimnasio) {
        jdbc.queryForList("SELECT id FROM socio_importaciones WHERE id = ? AND gimnasio_id = ? FOR UPDATE", UUID.class, id, gimnasio);
        return buscar(id, gimnasio);
    }

    private Importacion buscar(UUID id, UUID gimnasio) {
        return consultar("i.id = ? AND i.gimnasio_id = ?", id, gimnasio).stream().findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("Importación no encontrada"));
    }

    private List<Importacion> consultar(String donde, Object... datos) {
        return jdbc.query("""
                SELECT i.*, i.deshecha_en IS NULL AND i.invitados_en IS NULL AND i.creada_en > now() - interval '24 hours'
                       AND NOT EXISTS (
                         SELECT 1 FROM socios s JOIN usuarios u ON u.id = s.usuario_id
                          WHERE s.importacion_id = i.id AND (NOT u.debe_cambiar_password
                             OR EXISTS (SELECT 1 FROM pagos x WHERE x.socio_id = s.usuario_id)
                             OR EXISTS (SELECT 1 FROM asistencias x WHERE x.socio_id = s.usuario_id)
                             OR EXISTS (SELECT 1 FROM ventas_productos x WHERE x.socio_id = s.usuario_id)
                             OR EXISTS (SELECT 1 FROM rutinas x WHERE x.socio_id = s.usuario_id)
                             OR EXISTS (SELECT 1 FROM solicitudes_pago_membresia x WHERE x.socio_id = s.usuario_id)
                             OR EXISTS (SELECT 1 FROM controles_biometricos x WHERE x.socio_id = s.usuario_id)
                             OR EXISTS (SELECT 1 FROM conversaciones x WHERE x.socio_id = s.usuario_id)
                             OR EXISTS (SELECT 1 FROM congelaciones x WHERE x.socio_id = s.usuario_id)
                             OR EXISTS (SELECT 1 FROM clase_reservas x WHERE x.socio_id = s.usuario_id))) AS reversible
                  FROM socio_importaciones i WHERE\s""" + donde, (fila, numero) -> new Importacion(
                        fila.getObject("id", UUID.class), fila.getString("archivo"), fila.getInt("importados"), fila.getString("creada_por"),
                        fila.getObject("creada_en", OffsetDateTime.class), fila.getObject("invitados_en", OffsetDateTime.class),
                        fila.getObject("deshecha_en", OffsetDateTime.class), fila.getBoolean("reversible")), datos);
    }
}
