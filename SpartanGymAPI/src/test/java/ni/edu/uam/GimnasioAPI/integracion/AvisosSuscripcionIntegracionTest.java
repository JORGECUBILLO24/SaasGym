package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.services.AvisoSuscripcionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** El dueño se entera por correo de que su suscripción vence, aunque no entre al panel. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class AvisosSuscripcionIntegracionTest extends SuscripcionesPostgresBase {

    @Autowired private AvisoSuscripcionService avisos;
    private UUID gimnasio;
    private Cuenta dueno;

    @BeforeEach
    void preparar() {
        when(notificacionService.correoConfigurado()).thenReturn(true);
        gimnasio = crearGimnasio();
        dueno = crearCuenta(gimnasio, "ROLE_ADMIN");
    }

    @Test
    void avisaUnaVezEnCadaMomentoYSoloAlDueno() throws Exception {
        Cuenta recepcion = crearCuenta(gimnasio, "ROLE_RECEPCIONISTA");
        conCobroHasta(gimnasio, HOY.plusDays(20));
        avisos.revisar();
        verify(notificacionService, never()).enviarCorreoPlataforma(eq(dueno.correo()), any(), any(), any());

        for (int[] caso : new int[][]{{14, 1}, {15, 1}, {18, 2}, {21, 3}, {24, 4}, {25, 4}, {40, 4}}) {
            es(HOY.plusDays(caso[0]));
            avisos.revisar();
            avisos.revisar();
            verify(notificacionService, times(caso[1])).enviarCorreoPlataforma(eq(dueno.correo()), any(), any(), any());
        }
        verify(notificacionService).enviarCorreoPlataforma(eq(dueno.correo()), contains("suspendió"), any(), any());
        verify(notificacionService, never()).enviarCorreoPlataforma(eq(recepcion.correo()), any(), any(), any());
    }

    @Test
    void alRenovarVuelveAAvisarEnElSiguienteVencimiento() throws Exception {
        conCobroHasta(gimnasio, HOY.plusDays(7));
        avisos.revisar();
        conCobroHasta(gimnasio, HOY.plusDays(37));
        es(HOY.plusDays(30));
        avisos.revisar();
        verify(notificacionService, times(2)).enviarCorreoPlataforma(eq(dueno.correo()), any(), any(), any());
    }

    @Test
    void sinCorreoConfiguradoNoSeDaPorAvisado() throws Exception {
        conCobroHasta(gimnasio, HOY.plusDays(7));
        when(notificacionService.correoConfigurado()).thenReturn(false);
        avisos.revisar();
        verify(notificacionService, never()).enviarCorreoPlataforma(any(), any(), any(), any());

        when(notificacionService.correoConfigurado()).thenReturn(true);
        avisos.revisar();
        verify(notificacionService).enviarCorreoPlataforma(eq(dueno.correo()), any(), any(), any());
        clearInvocations(notificacionService);
    }
}
