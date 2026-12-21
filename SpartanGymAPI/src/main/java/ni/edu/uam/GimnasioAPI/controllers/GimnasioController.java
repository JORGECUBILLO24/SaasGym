package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.RegistroGimnasioRequest;
import ni.edu.uam.GimnasioAPI.dto.RegistroGimnasioResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import ni.edu.uam.GimnasioAPI.services.RegistroGimnasioService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/gimnasios")
@RequiredArgsConstructor
public class GimnasioController {

    private final GimnasioRepository gimnasioRepository;
    private final RegistroGimnasioService registroGimnasioService;

    /**
     * HU-01: solo el superadministrador de la plataforma da de alta gimnasios. La sesión es la
     * de su propio gimnasio; recién después de autorizar se cambia al id del gimnasio nuevo,
     * para que todo lo que se crea (administrador, sucursal, configuración) quede en él.
     */
    @PostMapping("/registro")
    @PreAuthorize("hasRole('SUPERADMIN')")
    public ResponseEntity<RegistroGimnasioResponse> registrar(
            @RequestBody @jakarta.validation.Valid RegistroGimnasioRequest request) {
        UUID gimnasioDelSuperadmin = TenantContext.requireTenantId();
        TenantContext.setTenant(UUID.randomUUID());
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(registroGimnasioService.registrar(request));
        } catch (DataIntegrityViolationException e) {
            String detalle = e.getMostSpecificCause().getMessage();
            if (detalle != null && (detalle.contains("ux_gimnasios_nombre_comercial_ci")
                    || detalle.contains("ux_gimnasios_slug_ci"))) {
                throw new ConflictoException("El nombre comercial o slug ya está registrado.");
            }
            throw e;
        } finally {
            TenantContext.setTenant(gimnasioDelSuperadmin);
        }
    }

    @GetMapping
    @PreAuthorize("hasRole('SUPERADMIN')")
    public List<Gimnasio> listarTodos() {
        return gimnasioRepository.findByEsPlataformaFalse();
    }
}
