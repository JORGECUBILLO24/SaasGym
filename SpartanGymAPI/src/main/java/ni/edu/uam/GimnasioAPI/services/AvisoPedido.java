package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.models.VentaProducto;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.RoundingMode;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class AvisoPedido {

    private final PersonalRepository personalRepository;
    private final NotificacionService notificacionService;
    private final ConfiguracionAppService configuracionAppService;

    public void enviarAlConfirmar(VentaProducto venta) {
        List<Usuario> destinatarios = personalRepository
                .findBySucursal_IdAndUsuario_ActivoTrueAndUsuario_Rol_Nombre(
                        venta.getSucursal().getId(), "ROLE_RECEPCIONISTA")
                .stream()
                .map(Personal::getUsuario)
                .toList();
        if (destinatarios.isEmpty()) {
            return;
        }

        long cantidadProductos = venta.getDetalles().stream()
                .mapToLong(detalle -> detalle.getCantidad())
                .sum();
        String cantidad = cantidadProductos == 1 ? "producto" : "productos";
        String mensaje = "Nuevo pedido " + venta.getCodigoPedido() + ": " + cantidadProductos + " "
                + cantidad + ", total " + ni.edu.uam.GimnasioAPI.util.FormatoMoneda.formato(
                        venta.getTotal(), configuracionAppService.monedaActual());

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    notificacionService.registrarAvisosPedido(destinatarios, "Nuevo pedido", mensaje);
                } catch (RuntimeException e) {
                    log.error("No se pudo notificar el pedido {} a recepción: {}",
                            venta.getCodigoPedido(), e.getMessage(), e);
                }
            }
        });
    }
}
