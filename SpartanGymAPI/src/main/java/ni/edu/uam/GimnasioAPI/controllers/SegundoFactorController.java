package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.exceptions.SegundoFactorException;
import ni.edu.uam.GimnasioAPI.security.LimitadorIntentos;
import ni.edu.uam.GimnasioAPI.security.UserDetailsImpl;
import ni.edu.uam.GimnasioAPI.services.SegundoFactorService;
import ni.edu.uam.GimnasioAPI.services.SegundoFactorService.CodigosResponse;
import ni.edu.uam.GimnasioAPI.services.SegundoFactorService.EstadoResponse;
import ni.edu.uam.GimnasioAPI.services.SegundoFactorService.InicioResponse;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.function.Supplier;

/** El código del teléfono de quien administra la plataforma. Solo SUPERADMIN, por la ruta. */
@RestController
@RequestMapping("/api/plataforma/segundo-factor")
@RequiredArgsConstructor
public class SegundoFactorController {

    private final SegundoFactorService segundoFactor;
    private final LimitadorIntentos limitador;

    public record Datos(String password, String codigo) {}

    @GetMapping
    public EstadoResponse estado(@AuthenticationPrincipal UserDetailsImpl sesion) {
        return segundoFactor.estado(sesion.getUsuario().getId());
    }

    @PostMapping("/iniciar")
    public InicioResponse iniciar(@RequestBody Datos datos, @AuthenticationPrincipal UserDetailsImpl sesion) {
        return conLimite(sesion, () -> segundoFactor.iniciar(sesion.getUsuario(), datos.password()));
    }

    @PostMapping("/activar")
    public CodigosResponse activar(@RequestBody Datos datos, @AuthenticationPrincipal UserDetailsImpl sesion) {
        return conLimite(sesion, () -> segundoFactor.activar(sesion.getUsuario().getId(), datos.codigo()));
    }

    @PostMapping("/desactivar")
    public EstadoResponse desactivar(@RequestBody Datos datos, @AuthenticationPrincipal UserDetailsImpl sesion) {
        return conLimite(sesion, () -> {
            segundoFactor.desactivar(sesion.getUsuario(), datos.password(), datos.codigo());
            return segundoFactor.estado(sesion.getUsuario().getId());
        });
    }

    /** Una sesión robada no puede probar contraseñas ni códigos sin fin. */
    private <T> T conLimite(UserDetailsImpl sesion, Supplier<T> accion) {
        String clave = "segundo-factor:" + sesion.getUsuario().getId();
        limitador.verificar(clave, LimitadorIntentos.FALLOS_DE_PASSWORD);
        try {
            return accion.get();
        } catch (SegundoFactorException | ReglaNegocioException e) {
            limitador.registrar(clave, LimitadorIntentos.FALLOS_DE_PASSWORD);
            throw e;
        }
    }
}
