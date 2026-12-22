package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.models.VentaProducto;
import ni.edu.uam.GimnasioAPI.models.VentaProductoDetalle;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AvisoPedidoTest {

    private final PersonalRepository personalRepository = mock(PersonalRepository.class);
    private final NotificacionService notificacionService = mock(NotificacionService.class);
    private final ConfiguracionAppService configuracionAppService = mock(ConfiguracionAppService.class);
    private final AvisoPedido avisoPedido = new AvisoPedido(personalRepository, notificacionService, configuracionAppService);

    @AfterEach
    void limpiar() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void registraAvisoSoloDespuesDelCommit_ySoloParaRecepcionistasActivosDeLaSucursal() {
        UUID sucursalId = UUID.randomUUID();
        Usuario recepcionista = new Usuario();
        Personal personal = new Personal();
        personal.setUsuario(recepcionista);
        when(personalRepository.findBySucursal_IdAndUsuario_ActivoTrueAndUsuario_Rol_Nombre(
                sucursalId, "ROLE_RECEPCIONISTA")).thenReturn(List.of(personal));
        TransactionSynchronizationManager.initSynchronization();

        avisoPedido.enviarAlConfirmar(venta(sucursalId));

        verifyNoInteractions(notificacionService);
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

        verify(personalRepository).findBySucursal_IdAndUsuario_ActivoTrueAndUsuario_Rol_Nombre(
                sucursalId, "ROLE_RECEPCIONISTA");
        verify(notificacionService).registrarAvisosPedido(List.of(recepcionista), "Nuevo pedido",
                "Nuevo pedido P-AB12CD: 3 productos, total C$ 125.50");
    }

    @Test
    void noRegistraAvisoSiLaTransaccionSeRevierte() {
        UUID sucursalId = UUID.randomUUID();
        when(personalRepository.findBySucursal_IdAndUsuario_ActivoTrueAndUsuario_Rol_Nombre(
                sucursalId, "ROLE_RECEPCIONISTA")).thenReturn(List.of(new Personal()));
        TransactionSynchronizationManager.initSynchronization();

        avisoPedido.enviarAlConfirmar(venta(sucursalId));
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verifyNoInteractions(notificacionService);
    }

    @Test
    void noEnviaAntesDelCommitCuandoNoHayTransaccionActiva() {
        when(personalRepository.findBySucursal_IdAndUsuario_ActivoTrueAndUsuario_Rol_Nombre(
                any(), any())).thenReturn(List.of(new Personal()));

        assertThatThrownBy(() -> avisoPedido.enviarAlConfirmar(venta(UUID.randomUUID())))
                .isInstanceOf(IllegalStateException.class);

        verifyNoInteractions(notificacionService);
    }

    private VentaProducto venta(UUID sucursalId) {
        Sucursal sucursal = new Sucursal();
        sucursal.setId(sucursalId);
        VentaProducto venta = new VentaProducto();
        venta.setSucursal(sucursal);
        venta.setCodigoPedido("P-AB12CD");
        venta.setTotal(new BigDecimal("125.50"));

        VentaProductoDetalle primero = new VentaProductoDetalle();
        primero.setCantidad(2);
        VentaProductoDetalle segundo = new VentaProductoDetalle();
        segundo.setCantidad(1);
        venta.setDetalles(List.of(primero, segundo));
        return venta;
    }
}
