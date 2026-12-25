package ni.edu.uam.GimnasioAPI.controllers;

import lombok.RequiredArgsConstructor;
import ni.edu.uam.GimnasioAPI.dto.AnularRequest;
import ni.edu.uam.GimnasioAPI.dto.ConfirmarPedidoRequest;
import ni.edu.uam.GimnasioAPI.dto.PedidoSocioRequest;
import ni.edu.uam.GimnasioAPI.dto.VentaProductoDetalleRequest;
import ni.edu.uam.GimnasioAPI.dto.VentaProductoRequest;
import ni.edu.uam.GimnasioAPI.dto.VentaProductoResponse;
import ni.edu.uam.GimnasioAPI.services.VentaProductoService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/ventas/productos")
@RequiredArgsConstructor
public class VentaProductoController {
    private final VentaProductoService service;
    private final ni.edu.uam.GimnasioAPI.services.EnviosUnicos enviosUnicos;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    public ResponseEntity<List<VentaProductoResponse>> listar(Authentication auth) {
        return ResponseEntity.ok(service.listar(auth));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    public ResponseEntity<VentaProductoResponse> obtener(@PathVariable UUID id, Authentication auth) {
        return ResponseEntity.ok(service.obtener(id, auth));
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA')")
    public ResponseEntity<Object> vender(@RequestBody VentaProductoRequest request, Authentication auth) {
        return enviosUnicos.unaVez(request, () -> service.vender(request, auth));
    }

    @PostMapping("/{id}/anular")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Object> anular(@PathVariable UUID id, @RequestBody AnularRequest request, Authentication auth) {
        return enviosUnicos.unaVez(request, () -> service.anular(id, request.motivo(), auth));
    }

    // El entrenador vende desde la app; la sucursal sale de su perfil.
    @PostMapping("/entrenador")
    @PreAuthorize("hasRole('ENTRENADOR')")
    public ResponseEntity<Object> venderComoEntrenador(@RequestBody VentaProductoRequest request, Authentication auth) {
        return enviosUnicos.unaVez(request, () -> service.venderComoEntrenador(request, auth));
    }

    // Pedido del socio desde la app (carrito): genera el código para pagar en recepción.
    @PostMapping("/pedido")
    @PreAuthorize("hasAuthority('ROLE_SOCIO')")
    public ResponseEntity<Object> crearPedido(@RequestBody PedidoSocioRequest request, Authentication auth) {
        return enviosUnicos.unaVez(request, () -> service.crearPedidoSocio(request, auth));
    }

    @GetMapping("/mis-pedidos")
    @PreAuthorize("hasAuthority('ROLE_SOCIO')")
    public ResponseEntity<List<VentaProductoResponse>> misPedidos(Authentication auth) {
        return ResponseEntity.ok(service.misPedidos(auth));
    }

    @GetMapping("/pedido/{codigo}")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA', 'ENTRENADOR')")
    public ResponseEntity<VentaProductoResponse> buscarPedido(@PathVariable String codigo, Authentication auth) {
        return ResponseEntity.ok(service.buscarPedido(codigo, auth));
    }

    @PostMapping("/pedido/{codigo}/confirmar")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA', 'ENTRENADOR')")
    public ResponseEntity<Object> confirmarPedido(@PathVariable String codigo,
                                                                 @RequestBody(required = false) ConfirmarPedidoRequest request,
                                                                 Authentication auth) {
        return enviosUnicos.unaVez(request, () -> service.confirmarPedido(codigo, request, auth));
    }

    @PostMapping("/pedido/{codigo}/cancelar")
    @PreAuthorize("hasAnyRole('ADMIN', 'RECEPCIONISTA', 'ENTRENADOR')")
    public ResponseEntity<VentaProductoResponse> cancelarPedido(@PathVariable String codigo, Authentication auth) {
        return ResponseEntity.ok(service.cancelarPedido(codigo, auth));
    }

    // El socio compra/reserva un producto desde la app para retirarlo en recepcion.
    @PostMapping("/mi-compra")
    @PreAuthorize("hasAuthority('ROLE_SOCIO')")
    public ResponseEntity<Object> comprarComoSocio(@RequestBody VentaProductoDetalleRequest request, Authentication auth) {
        return enviosUnicos.unaVez(request, () -> service.comprarComoSocio(request, auth));
    }
}
