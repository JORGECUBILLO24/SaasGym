package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.dto.AdministradorGimnasioResponse;
import ni.edu.uam.GimnasioAPI.dto.EnlaceAcceso;
import ni.edu.uam.GimnasioAPI.dto.GimnasioPlataformaResponse;
import ni.edu.uam.GimnasioAPI.dto.RegistroGimnasioRequest;
import ni.edu.uam.GimnasioAPI.dto.RegistroGimnasioResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PlataformaRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.springframework.security.core.Authentication;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Lo que hace quien administra la plataforma. En el log va su id y no su correo: esa cuenta es la
 * llave de todos los gimnasios. Su correo solo queda en el registro de enlaces generados.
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

    @Transactional(readOnly = true)
    public List<GimnasioPlataformaResponse> listarGimnasios() {
        return plataformaRepository.listar(FechaNegocio.hoy());
    }

    /**
     * Suspendido, nadie entra y las sesiones abiertas dejan de servir. Al reactivarlo no reviven:
     * cada quien vuelve a iniciar sesión.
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
