package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** HU-03: las credenciales salen solo cuando el alta se confirmó, con el slug y el enlace de la web. */
class AvisoCredencialesTest {

    private final NotificacionService notificaciones = mock(NotificacionService.class);
    private final GimnasioRepository gimnasios = mock(GimnasioRepository.class);
    private final AvisoCredenciales aviso = new AvisoCredenciales(notificaciones, gimnasios);
    private final UUID gimnasioId = UUID.randomUUID();

    @BeforeEach
    void preparar() {
        ReflectionTestUtils.setField(aviso, "urlRestablecer", "https://gimnasio.example.com/restablecer-contrasena");
        Gimnasio gimnasio = new Gimnasio();
        gimnasio.setId(gimnasioId);
        gimnasio.setSlug("gym-prueba");
        when(gimnasios.findById(gimnasioId)).thenReturn(Optional.of(gimnasio));
    }

    @AfterEach
    void limpiar() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void dentroDeUnaTransaccionEsperaAlCommitParaEnviar() {
        TransactionSynchronizationManager.initSynchronization();

        aviso.enviarAlConfirmar(gimnasioId, "recepcion@ejemplo.com", "Ana", "ROLE_RECEPCIONISTA", "Temporal123!");

        verify(notificaciones, never()).enviarCorreoCredenciales(any(), any(), any(), any(), any(), any(), any());
        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);
        verify(notificaciones).enviarCorreoCredenciales(gimnasioId, "recepcion@ejemplo.com", "Ana", "recepción",
                "gym-prueba", "Temporal123!", "https://gimnasio.example.com/login?gimnasio=gym-prueba");
    }

    @Test
    void siLaTransaccionSeRevierteNoSeEnviaNada() {
        TransactionSynchronizationManager.initSynchronization();

        aviso.enviarAlConfirmar(gimnasioId, "recepcion@ejemplo.com", "Ana", "ROLE_RECEPCIONISTA", "Temporal123!");
        TransactionSynchronizationManager.getSynchronizations()
                .forEach(s -> s.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK));

        verifyNoInteractions(notificaciones);
    }

    @Test
    void elEnlaceDeInicioSaleDelDominioDeLaWeb() {
        assertThat(aviso.enlaceLogin()).isEqualTo("https://gimnasio.example.com/login");
        assertThat(aviso.enlaceLogin("gym-norte")).isEqualTo("https://gimnasio.example.com/login?gimnasio=gym-norte");
        assertThat(aviso.enlaceLogin(" ")).isEqualTo("https://gimnasio.example.com/login");
    }
}
