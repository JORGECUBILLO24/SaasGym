package ni.edu.uam.GimnasioAPI.controllers;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.AdministradorGimnasioResponse;
import ni.edu.uam.GimnasioAPI.dto.EnlaceAcceso;
import ni.edu.uam.GimnasioAPI.dto.GimnasioPlataformaResponse;
import ni.edu.uam.GimnasioAPI.dto.RegistroGimnasioRequest;
import ni.edu.uam.GimnasioAPI.dto.RegistroGimnasioResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.DetalleGimnasioResponse;
import ni.edu.uam.GimnasioAPI.dto.SuscripcionDtos.ResumenPlataformaResponse;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import ni.edu.uam.GimnasioAPI.services.PlataformaService;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/** Administración de gimnasios. Solo SUPERADMIN: lo exige SecurityConfig para toda la ruta. */
@RestController
@RequestMapping("/api/plataforma")
@RequiredArgsConstructor
public class PlataformaController {

    private final PlataformaService plataformaService;

    public record EstadoRequest(@NotNull(message = "Indica si el gimnasio queda activo.") Boolean activo) {}

    public record EstadoResponse(UUID id, boolean activo) {}

    public record MonedaRequest(
            @NotBlank(message = "Indica la moneda del gimnasio.")
            @Pattern(regexp = "NIO|USD", message = "La moneda debe ser NIO o USD.")
            String moneda
    ) {}

    public record MonedaResponse(UUID id, String moneda) {}

    /** La franja de arriba: cuántos hay, cuánto se espera cobrar y a quién le toca. */
    @GetMapping("/resumen")
    public ResumenPlataformaResponse resumen() {
        return plataformaService.resumen();
    }

    @GetMapping("/gimnasios/{id}")
    public DetalleGimnasioResponse detalle(@PathVariable UUID id) {
        return plataformaService.detalle(id);
    }

    @GetMapping("/gimnasios")
    public List<GimnasioPlataformaResponse> listar() {
        return plataformaService.listarGimnasios();
    }

    @PatchMapping("/gimnasios/{id}/estado")
    public EstadoResponse cambiarEstado(@PathVariable UUID id, @Valid @RequestBody EstadoRequest request,
                                        @AuthenticationPrincipal UserDetailsImpl sesion) {
        return new EstadoResponse(id, plataformaService.cambiarEstado(id, request.activo(), sesion.getUsuario()));
    }

    @PutMapping("/gimnasios/{id}/moneda")
    public MonedaResponse cambiarMoneda(@PathVariable UUID id, @Valid @RequestBody MonedaRequest request,
                                        Authentication auth) {
        return new MonedaResponse(id, plataformaService.cambiarMoneda(id, request.moneda(), auth));
    }

    /** Da de alta un gimnasio con su primer administrador y devuelve el enlace para que entre. */
    @PostMapping("/gimnasios")
    @ResponseStatus(HttpStatus.CREATED)
    public RegistroGimnasioResponse registrar(@Valid @RequestBody RegistroGimnasioRequest request,
                                              @AuthenticationPrincipal UserDetailsImpl sesion) {
        return plataformaService.registrar(request, sesion.getUsuario());
    }

    @GetMapping("/gimnasios/{id}/administradores")
    public List<AdministradorGimnasioResponse> administradores(@PathVariable UUID id) {
        return plataformaService.administradores(id);
    }

    @PostMapping("/gimnasios/{id}/administradores/{usuarioId}/enlace-acceso")
    public EnlaceAcceso generarEnlaceAcceso(@PathVariable UUID id, @PathVariable UUID usuarioId,
                                            @AuthenticationPrincipal UserDetailsImpl sesion) {
        return plataformaService.generarEnlaceAcceso(id, usuarioId, sesion.getUsuario());
    }
}
