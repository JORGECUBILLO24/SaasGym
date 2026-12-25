package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.dto.AdministradorGimnasioResponse;
import ni.edu.uam.GimnasioAPI.dto.EnlaceAcceso;
import ni.edu.uam.GimnasioAPI.dto.GimnasioPlataformaResponse;
import ni.edu.uam.GimnasioAPI.dto.RegistroGimnasioRequest;
import ni.edu.uam.GimnasioAPI.dto.RegistroGimnasioResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.DetalleGimnasioResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.MontoPorMoneda;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.ResumenPlataformaResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PlataformaRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.ReglaSuscripcion.Estado;
import org.springframework.security.core.Authentication;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Lo que hace quien administra la plataforma. En el log va su id y no su correo: esa cuenta es la
 * llave de todos los gimnasios. Su correo queda en la base, en lo que ve la propia plataforma: los
 * enlaces generados, los pagos y el historial de cada gimnasio.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PlataformaService {

    private final PlataformaRepository plataformaRepository;
    private final GimnasioRepository gimnasioRepository;
    private final RegistroGimnasioService registroGimnasioService;
    private final PasswordResetService passwordResetService;
    private final ConfiguracionAppService configuracionAppService;
    private final SuscripcionService suscripcionService;
    private final PlanPlataformaService planPlataformaService;

    @Transactional(readOnly = true)
    public List<GimnasioPlataformaResponse> listarGimnasios() {
        return plataformaRepository.listar(FechaNegocio.hoy());
    }

    /** Sale de la misma lista que ve la plataforma: las cifras de arriba siempre cuadran con las de abajo. */
    @Transactional(readOnly = true)
    public ResumenPlataformaResponse resumen() {
        List<GimnasioPlataformaResponse> todos = listarGimnasios();
        List<GimnasioPlataformaResponse> activos = todos.stream()
                .filter(gimnasio -> gimnasio.activo() && !es(Estado.SUSPENDIDO_POR_PAGO).test(gimnasio)).toList();
        // Una suma por moneda: nunca se mezclan ni se convierten.
        Map<String, BigDecimal> ingresos = new TreeMap<>();
        activos.stream()
                .filter(es(Estado.SIN_COBRO).negate().and(gimnasio -> !gimnasio.suscripcion().enPrueba()))
                .forEach(gimnasio -> ingresos.merge(gimnasio.suscripcion().monedaCobro(), gimnasio.suscripcion().total(), BigDecimal::add));
        return new ResumenPlataformaResponse(
                activos.size(),
                activos.stream().mapToLong(GimnasioPlataformaResponse::sociosConAccesoHoy).sum(),
                ingresos.entrySet().stream().map(suma -> new MontoPorMoneda(suma.getKey(), suma.getValue())).toList(),
                activos.stream().filter(es(Estado.POR_VENCER)).count(),
                activos.stream().filter(es(Estado.VENCIDO)).count(),
                todos.stream().filter(es(Estado.SUSPENDIDO_POR_PAGO)).count(),
                todos.stream().filter(gimnasio -> gimnasio.suscripcion().porDarDeBaja()).count());
    }

    private static Predicate<GimnasioPlataformaResponse> es(Estado estado) {
        return gimnasio -> gimnasio.suscripcion().estado() == estado;
    }

    @Transactional(readOnly = true)
    public DetalleGimnasioResponse detalle(UUID gimnasioId) {
        LocalDate hoy = FechaNegocio.hoy();
        GimnasioPlataformaResponse cifras = plataformaRepository.buscar(gimnasioId, hoy)
                .orElseThrow(() -> new RecursoNoEncontradoException("Gimnasio no encontrado"));
        Gimnasio gimnasio = gimnasioRepository.findById(gimnasioId)
                .orElseThrow(() -> new RecursoNoEncontradoException("Gimnasio no encontrado"));
        return new DetalleGimnasioResponse(cifras.id(), cifras.nombre(), cifras.slug(), cifras.moneda(), cifras.activo(),
                cifras.suspendidoManual(), cifras.fechaAlta(), cifras.sucursales(), cifras.sociosRegistrados(),
                cifras.sociosConAccesoHoy(), cifras.ultimaActividad(), gimnasio.getCorreo(), gimnasio.getTelefono(),
                plataformaRepository.sociosNuevosPorMes(gimnasioId, hoy), suscripcionService.detalle(gimnasioId),
                suscripcionService.pagos(gimnasioId), suscripcionService.historial(gimnasioId),
                planPlataformaService.delGimnasio(gimnasioId), cifras.numero());
    }

    /**
     * Suspendido, nadie entra y las sesiones abiertas dejan de servir. Al reactivarlo no reviven:
     * cada quien vuelve a iniciar sesión.
     *
     * <p>Reactivarlo no quita la suspensión por pago, si también la tiene.
     */
    @Transactional
    public boolean cambiarEstado(UUID gimnasioId, boolean activo, Usuario autor) {
        Gimnasio gimnasio = gimnasioRepository.bloquearPorId(gimnasioId)
                .filter(encontrado -> !Boolean.TRUE.equals(encontrado.getEsPlataforma()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Gimnasio no encontrado"));
        if (gimnasio.getActivo() == activo) {
            return activo;
        }
        gimnasio.setActivo(activo);
        gimnasioRepository.save(gimnasio);
        // También al reactivar: un login que ya había pasado el filtro cuando se suspendió termina
        // después y sale con la versión nueva.
        plataformaRepository.cerrarSesiones(gimnasioId);
        suscripcionService.anotarCambioManual(gimnasioId, activo, autor);
        log.info("Gimnasio {} {} por la cuenta de plataforma {}", gimnasio.getSlug(),
                activo ? "reactivado" : "suspendido", autor.getId());
        return activo;
    }

    /** La plataforma selecciona el gimnasio antes de abrir la transacción de configuración. */
    public String cambiarMoneda(UUID gimnasioId, String moneda, Authentication auth) {
        return TenantContext.ejecutarEn(gimnasioId, () -> {
            gimnasioRepository.findById(gimnasioId)
                    .filter(encontrado -> !Boolean.TRUE.equals(encontrado.getEsPlataforma()))
                    .orElseThrow(() -> new RecursoNoEncontradoException("Gimnasio no encontrado"));
            Map<String, Object> configuracion = new LinkedHashMap<>(configuracionAppService.obtener());
            configuracion.remove("currencyLocked");
            configuracion.put("currency", moneda);
            return String.valueOf(configuracionAppService.guardar(configuracion, auth).get("currency"));
        });
    }

    @Transactional(readOnly = true)
    public List<AdministradorGimnasioResponse> administradores(UUID gimnasioId) {
        gimnasioRepository.findById(gimnasioId)
                .filter(encontrado -> !Boolean.TRUE.equals(encontrado.getEsPlataforma()))
                .orElseThrow(() -> new RecursoNoEncontradoException("Gimnasio no encontrado"));
        return plataformaRepository.administradoresActivos(gimnasioId);
    }

    // Los dos que siguen no llevan @Transactional: el gimnasio se elige antes de abrir la transacción.

    public EnlaceAcceso generarEnlaceAcceso(UUID gimnasioId, UUID usuarioId, Usuario autor) {
        return TenantContext.ejecutarEn(gimnasioId, () -> passwordResetService.emitirEnlaceAcceso(usuarioId, autor));
    }

    /** Todo lo que se crea (administrador, sucursal, configuración) queda en el gimnasio nuevo. */
    public RegistroGimnasioResponse registrar(RegistroGimnasioRequest request, Usuario autor) {
        try {
            return TenantContext.ejecutarEn(UUID.randomUUID(),
                    () -> registroGimnasioService.registrar(request, autor));
        } catch (DataIntegrityViolationException e) {
            // Dos altas a la vez: pasaron la comprobación previa y la base rechazó la segunda.
            String detalle = String.valueOf(e.getMostSpecificCause().getMessage());
            if (detalle.contains("ux_gimnasios_nombre_comercial_ci") || detalle.contains("ux_gimnasios_slug_ci")) {
                throw new ConflictoException("El nombre comercial o slug ya está registrado.");
            }
            throw e;
        }
    }
}
