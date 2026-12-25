package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.ClaseRequest;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.ClaseResponse;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.Reserva;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.ReservaRequest;
import ni.edu.uam.GimnasioAPI.dto.ClaseDtos.Sesion;
import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.NoAutenticadoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.MembresiaSocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import ni.edu.uam.GimnasioAPI.security.CambiosDePeticion;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ValidacionCuenta;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Clases que se repiten cada semana, con cupo. Se aparta lugar para los próximos siete días. */
@Service
@RequiredArgsConstructor
public class ClaseService {

    /** Con cuántos días de anticipación se aparta, contando hoy. */
    static final int DIAS_ABIERTOS = 7;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM");
    private static final String CLASES = "SELECT c.*, s.nombre AS sucursal FROM clases c JOIN sucursales s ON s.id = c.sucursal_id "
            + "WHERE c.gimnasio_id = ? AND c.quitada_en IS NULL ";
    private static final RowMapper<ClaseResponse> CLASE = (fila, numero) -> new ClaseResponse(
            fila.getObject("id", UUID.class), fila.getString("nombre"), fila.getString("descripcion"), fila.getString("instructor"),
            fila.getObject("sucursal_id", UUID.class), fila.getString("sucursal"), fila.getInt("dia_semana"),
            fila.getObject("hora", LocalTime.class).toString(), fila.getInt("minutos"), fila.getInt("cupo"));

    private final JdbcTemplate jdbc;
    private final UsuarioRepository usuarioRepository;
    private final SocioRepository socioRepository;
    private final MembresiaSocioRepository membresiaRepository;
    private final AlcanceSucursal alcanceSucursal;

    /** Quién pregunta y qué sucursal ve; {@code sucursal} null si las ve todas. */
    private record Quien(Usuario usuario, Socio socio, UUID sucursal) {
        boolean esSocio() {
            return socio != null;
        }
    }

    private record Ocupacion(int ocupados, UUID miReserva) {
    }

    @Transactional(readOnly = true)
    public List<Sesion> semana(Authentication auth) {
        Quien quien = quien(auth);
        UUID gimnasio = TenantContext.requireTenantId();
        LocalDate hoy = FechaNegocio.hoy();
        List<ClaseResponse> clases = jdbc.query(CLASES + "AND (?::uuid IS NULL OR c.sucursal_id = ?)", CLASE, gimnasio, quien.sucursal(), quien.sucursal());
        Map<String, Ocupacion> ocupacion = new HashMap<>();
        jdbc.query("SELECT clase_id, fecha, count(*) AS ocupados, min(id::text) FILTER (WHERE socio_id = ?) AS mia FROM clase_reservas "
                + "WHERE gimnasio_id = ? AND fecha BETWEEN ? AND ? GROUP BY clase_id, fecha", fila -> {
            String mia = fila.getString("mia");
            ocupacion.put(fila.getString("clase_id") + fila.getObject("fecha", LocalDate.class),
                    new Ocupacion(fila.getInt("ocupados"), mia == null ? null : UUID.fromString(mia)));
        }, quien.usuario().getId(), gimnasio, hoy, hoy.plusDays(DIAS_ABIERTOS - 1L));

        List<Sesion> sesiones = new ArrayList<>();
        for (int i = 0; i < DIAS_ABIERTOS; i++) {
            LocalDate fecha = hoy.plusDays(i);
            for (ClaseResponse clase : clases) {
                if (clase.diaSemana() != fecha.getDayOfWeek().getValue()) {
                    continue;
                }
                Ocupacion lugar = ocupacion.getOrDefault(clase.id().toString() + fecha, new Ocupacion(0, null));
                sesiones.add(new Sesion(clase.id(), fecha, clase.nombre(), clase.descripcion(), clase.instructor(), clase.sucursalId(),
                        clase.sucursal(), clase.diaSemana(), clase.hora(), clase.minutos(), clase.cupo(), lugar.ocupados(),
                        empezo(fecha, clase.hora()), lugar.miReserva()));
            }
        }
        sesiones.sort(Comparator.comparing(Sesion::fecha).thenComparing(Sesion::hora).thenComparing(Sesion::nombre));
        return sesiones;
    }

    @Transactional
    public ClaseResponse crear(ClaseRequest pedido) {
        UUID id = UUID.randomUUID();
        UUID gimnasio = TenantContext.requireTenantId();
        ClaseResponse clase = validar(id, pedido, gimnasio);
        CambiosDePeticion.anotarSobre(pedido.nombre());
        jdbc.update("INSERT INTO clases (id, gimnasio_id, nombre, descripcion, instructor, sucursal_id, dia_semana, hora, minutos, cupo) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?::time, ?, ?)", id, gimnasio, clase.nombre(), clase.descripcion(), clase.instructor(),
                clase.sucursalId(), clase.diaSemana(), clase.hora(), clase.minutos(), clase.cupo());
        return clase;
    }

    @Transactional
    public ClaseResponse cambiar(UUID id, ClaseRequest pedido) {
        UUID gimnasio = TenantContext.requireTenantId();
        ClaseResponse antes = bloquear(id, gimnasio);
        ClaseResponse clase = validar(id, pedido, gimnasio);
        CambiosDePeticion.anotarSobre(pedido.nombre());
        jdbc.update("UPDATE clases SET nombre = ?, descripcion = ?, instructor = ?, sucursal_id = ?, dia_semana = ?, hora = ?::time, minutos = ?, cupo = ? WHERE id = ?",
                clase.nombre(), clase.descripcion(), clase.instructor(), clase.sucursalId(), clase.diaSemana(), clase.hora(), clase.minutos(), clase.cupo(), id);
        if (antes.diaSemana() != clase.diaSemana() || !antes.hora().equals(clase.hora()) || !antes.sucursalId().equals(clase.sucursalId())) {
            liberar(id, gimnasio, "Cambió una clase que apartaste",
                    "La clase " + clase.nombre() + " cambió de horario o de lugar y soltamos el tuyo. Mira el nuevo horario y vuelve a apartar.");
        }
        return clase;
    }

    @Transactional
    public void quitar(UUID id) {
        UUID gimnasio = TenantContext.requireTenantId();
        ClaseResponse clase = bloquear(id, gimnasio);
        jdbc.queryForList("SELECT nombre FROM clases WHERE id = ?", String.class, id).forEach(CambiosDePeticion::anotarSobre);
        jdbc.update("UPDATE clases SET quitada_en = now() WHERE id = ?", id);
        liberar(id, gimnasio, "Se canceló una clase", "La clase " + clase.nombre() + " ya no se da. Tu lugar quedó cancelado.");
    }

    @Transactional(readOnly = true)
    public List<Reserva> reservas(UUID claseId, LocalDate fecha, Authentication auth) {
        ClaseResponse clase = buscar(claseId, TenantContext.requireTenantId(), "");
        exigirSucursal(quien(auth), clase);
        return consultarReservas("r.clase_id = ? AND r.fecha = ? ORDER BY s.nombres, s.apellidos", claseId, fecha);
    }

    @Transactional
    public Reserva reservar(UUID claseId, ReservaRequest pedido, Authentication auth) {
        Quien quien = quien(auth);
        UUID gimnasio = TenantContext.requireTenantId();
        // La clase queda bloqueada hasta terminar: el último lugar lo ocupa uno solo.
        ClaseResponse clase = bloquear(claseId, gimnasio);
        exigirSucursal(quien, clase);
        Socio socio = aQuien(quien, pedido.socioId());
        LocalDate fecha = pedido.fecha();
        LocalDate hoy = FechaNegocio.hoy();
        if (fecha == null || fecha.getDayOfWeek().getValue() != clase.diaSemana()) {
            throw new ReglaNegocioException("Esa clase no se da ese día.");
        }
        if (fecha.isBefore(hoy) || empezo(fecha, clase.hora())) {
            throw new ReglaNegocioException("Esa clase ya empezó.");
        }
        if (fecha.isAfter(hoy.plusDays(DIAS_ABIERTOS - 1L))) {
            throw new ReglaNegocioException("Se aparta lugar con " + DIAS_ABIERTOS + " días de anticipación como máximo.");
        }
        String de = quien.esSocio() ? "Tu membresía" : "Su membresía";
        boolean vigente = Boolean.TRUE.equals(socio.getUsuario().getActivo()) && !"Suspendido".equalsIgnoreCase(socio.getEstadoAcceso())
                && (membresiaRepository.findBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Activa")
                .filter(membresia -> !membresia.getFechaVencimiento().isBefore(fecha)).isPresent()
                || membresiaRepository.findFirstBySocioUsuarioIdAndEstado(socio.getUsuarioId(), "Programada")
                .filter(membresia -> !membresia.getFechaInicio().isAfter(fecha) && !membresia.getFechaVencimiento().isBefore(fecha)).isPresent());
        if (!vigente) {
            throw new ReglaNegocioException(de + " no cubre ese día.");
        }
        if (socio.congeladoEl(fecha)) {
            throw new ReglaNegocioException(de + " está congelada ese día.");
        }
        int ocupados = jdbc.queryForObject("SELECT count(*) FROM clase_reservas WHERE clase_id = ? AND fecha = ? AND socio_id <> ?",
                Integer.class, claseId, fecha, socio.getUsuarioId());
        if (ocupados >= clase.cupo()) {
            throw new ConflictoException("La clase ya está llena.");
        }
        UUID id = UUID.randomUUID();
        if (jdbc.update("INSERT INTO clase_reservas (id, gimnasio_id, clase_id, socio_id, fecha, creada_por) VALUES (?, ?, ?, ?, ?, ?) ON CONFLICT DO NOTHING",
                id, gimnasio, claseId, socio.getUsuarioId(), fecha, quien.usuario().getEmail()) == 0) {
            throw new ConflictoException(quien.esSocio() ? "Ya tienes lugar en esta clase." : "Ese socio ya tiene lugar en esta clase.");
        }
        return new Reserva(id, claseId, fecha, socio.getUsuarioId(), socio.getNombres() + " " + socio.getApellidos(), socio.getTelefono(), null);
    }

    @Transactional
    public void soltar(UUID reservaId, Authentication auth) {
        Quien quien = quien(auth);
        Reserva reserva = reservaVisible(reservaId, quien);
        ClaseResponse clase = buscar(reserva.claseId(), TenantContext.requireTenantId(), "");
        if (reserva.fecha().isBefore(FechaNegocio.hoy()) || empezo(reserva.fecha(), clase.hora())) {
            throw new ReglaNegocioException("Esa clase ya empezó.");
        }
        jdbc.update("DELETE FROM clase_reservas WHERE id = ?", reservaId);
    }

    @Transactional
    public void marcarAsistencia(UUID reservaId, Boolean asistio, Authentication auth) {
        reservaVisible(reservaId, quien(auth));
        jdbc.update("UPDATE clase_reservas SET asistio = ? WHERE id = ?", asistio, reservaId);
    }

    private Reserva reservaVisible(UUID id, Quien quien) {
        Reserva reserva = consultarReservas("r.id = ?", id).stream().findFirst()
                .filter(una -> !quien.esSocio() || una.socioId().equals(quien.usuario().getId()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Reserva no encontrada"));
        if (!quien.esSocio()) {
            exigirSucursal(quien, buscar(reserva.claseId(), TenantContext.requireTenantId(), ""));
        }
        return reserva;
    }

    private List<Reserva> consultarReservas(String donde, Object... datos) {
        List<Object> todos = new ArrayList<>(List.of(TenantContext.requireTenantId()));
        todos.addAll(List.of(datos));
        return jdbc.query("SELECT r.id, r.clase_id, r.fecha, r.socio_id, s.nombres || ' ' || s.apellidos AS socio, s.telefono, r.asistio "
                        + "FROM clase_reservas r JOIN socios s ON s.usuario_id = r.socio_id WHERE r.gimnasio_id = ? AND " + donde,
                (fila, numero) -> new Reserva(fila.getObject("id", UUID.class), fila.getObject("clase_id", UUID.class),
                        fila.getObject("fecha", LocalDate.class), fila.getObject("socio_id", UUID.class), fila.getString("socio"),
                        fila.getString("telefono"), fila.getObject("asistio", Boolean.class)), todos.toArray());
    }

    /** Suelta los lugares de aquí en adelante y le avisa a cada quien. */
    private void liberar(UUID claseId, UUID gimnasio, String titulo, String mensaje) {
        LocalDate hoy = FechaNegocio.hoy();
        jdbc.query("DELETE FROM clase_reservas WHERE clase_id = ? AND fecha >= ? AND asistio IS NULL RETURNING socio_id, fecha",
                        (fila, numero) -> new Object[]{fila.getObject("socio_id", UUID.class), fila.getObject("fecha", LocalDate.class)}, claseId, hoy)
                .forEach(uno -> jdbc.update("INSERT INTO notificaciones (id, gimnasio_id, usuario_id, tipo, titulo, mensaje) VALUES (gen_random_uuid(), ?, ?, 'clase', ?, ?)",
                        gimnasio, uno[0], titulo, mensaje + " Era para el " + ((LocalDate) uno[1]).format(FECHA) + "."));
    }

    private Socio aQuien(Quien quien, UUID socioId) {
        if (quien.esSocio()) {
            if (socioId != null && !socioId.equals(quien.usuario().getId())) {
                throw new AccesoDenegadoException("Solo puedes apartar tu propio lugar.");
            }
            return quien.socio();
        }
        if (socioId == null) {
            throw new ReglaNegocioException("Elige al socio.");
        }
        return socioRepository.findById(socioId)
                .filter(socio -> alcanceSucursal.alcanzaSocio(quien.usuario(), socio))
                .orElseThrow(() -> new RecursoNoEncontradoException("Socio no encontrado"));
    }

    private Quien quien(Authentication auth) {
        Usuario usuario = usuarioRepository.findByEmailIgnoreCase(auth.getName())
                .orElseThrow(() -> new NoAutenticadoException("Usuario no encontrado"));
        if ("ROLE_SOCIO".equals(usuario.getRol().getNombre())) {
            Socio socio = socioRepository.findById(usuario.getId())
                    .orElseThrow(() -> new AccesoDenegadoException("Perfil de socio no encontrado"));
            return new Quien(usuario, socio, socio.getSucursal() == null ? null : socio.getSucursal().getId());
        }
        return new Quien(usuario, null, alcanceSucursal.sucursalRestringida(usuario).orElse(null));
    }

    private static void exigirSucursal(Quien quien, ClaseResponse clase) {
        if (quien.sucursal() != null && !quien.sucursal().equals(clase.sucursalId())) {
            throw new RecursoNoEncontradoException("Clase no encontrada");
        }
    }

    private ClaseResponse bloquear(UUID id, UUID gimnasio) {
        return buscar(id, gimnasio, " FOR UPDATE OF c");
    }

    private ClaseResponse buscar(UUID id, UUID gimnasio, String bloqueo) {
        return jdbc.query(CLASES + "AND c.id = ?" + bloqueo, CLASE, gimnasio, id).stream().findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("Clase no encontrada"));
    }

    private static boolean empezo(LocalDate fecha, String hora) {
        return !FechaNegocio.ahora().isBefore(fecha.atTime(LocalTime.parse(hora)));
    }

    private ClaseResponse validar(UUID id, ClaseRequest pedido, UUID gimnasio) {
        if (pedido == null) {
            throw new ReglaNegocioException("Faltan los datos de la clase.");
        }
        String nombre = ValidacionCuenta.opcional(ValidacionCuenta.requerido(pedido.nombre(), "nombre"), "nombre", 80);
        int dia = entre(pedido.diaSemana(), 1, 7, "Elige el día de la semana.");
        int minutos = entre(pedido.minutos(), 10, 300, "La clase dura entre 10 y 300 minutos.");
        int cupo = entre(pedido.cupo(), 1, 500, "El cupo va de 1 a 500 personas.");
        String hora;
        try {
            hora = LocalTime.parse(pedido.hora() == null ? "" : pedido.hora().trim()).withSecond(0).withNano(0).toString();
        } catch (DateTimeParseException e) {
            throw new ReglaNegocioException("Escribe la hora en que empieza.");
        }
        String sucursal = jdbc.queryForList("SELECT nombre FROM sucursales WHERE id = ? AND gimnasio_id = ?", String.class, pedido.sucursalId(), gimnasio)
                .stream().findFirst().orElseThrow(() -> new RecursoNoEncontradoException("Sucursal no encontrada"));
        return new ClaseResponse(id, nombre, ValidacionCuenta.opcional(pedido.descripcion(), "descripción", 300),
                ValidacionCuenta.opcional(pedido.instructor(), "instructor", 100), pedido.sucursalId(), sucursal, dia, hora, minutos, cupo);
    }

    private static int entre(Integer valor, int minimo, int maximo, String mensaje) {
        if (valor == null || valor < minimo || valor > maximo) {
            throw new ReglaNegocioException(mensaje);
        }
        return valor;
    }
}
