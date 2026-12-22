package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.models.CuentaBancaria;
import ni.edu.uam.GimnasioAPI.models.Notificacion;
import ni.edu.uam.GimnasioAPI.models.Pago;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.SolicitudPagoMembresia;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Render guarda en UTC. Lo que pasó el 20 a las 8:15 de la noche en Managua está en la base como el 21 a las
 * 2:15; sin zona, la web y la app lo mostraban con la fecha del día siguiente. Va con la hora del gimnasio
 * escrita y su desfase: la web lo convierte y la app instalada, que lee los dígitos tal cual, también acierta.
 */
@JsonTest
class FechasConZonaTest {

    private static final LocalDateTime EN_LA_BASE = LocalDateTime.of(2026, 12, 21, 2, 15);
    private static final String DE_NOCHE = "2026-12-20T20:15:00-06:00";

    @Autowired private ObjectMapper json;
    private TimeZone zonaOriginal;

    @BeforeEach
    void servidorEnUtc() {
        zonaOriginal = TimeZone.getDefault();
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
    }

    @AfterEach
    void restablecer() {
        TimeZone.setDefault(zonaOriginal);
    }

    @Test
    void renovacionesYPagosDeLaApp() {
        Pago pago = new Pago();
        pago.setSocio(new Socio());
        pago.setFechaTransaccion(EN_LA_BASE);
        assertThat(fecha(PagoOperacionResponse.desde(pago), "fechaTransaccion")).isEqualTo(DE_NOCHE);
    }

    @Test
    void asistencias() {
        Asistencia asistencia = new Asistencia();
        asistencia.setSocio(new Socio());
        asistencia.setFechaHora(EN_LA_BASE);
        assertThat(fecha(AsistenciaResponse.desde(asistencia), "fechaHora")).isEqualTo(DE_NOCHE);
    }

    @Test
    void notificacionesYMensajes() {
        Notificacion aviso = new Notificacion();
        aviso.setFechaCreacion(EN_LA_BASE);
        assertThat(fecha(NotificacionOperacionResponse.desde(aviso), "fechaCreacion")).isEqualTo(DE_NOCHE);
        assertThat(fecha(NotificacionGlobalResponse.desde(aviso), "fechaCreacion")).isEqualTo(DE_NOCHE);
    }

    @Test
    void transferencias() {
        SolicitudPagoMembresia solicitud = new SolicitudPagoMembresia();
        solicitud.setSocio(new Socio());
        solicitud.setTipoMembresia(new TipoMembresia());
        solicitud.setCuentaBancaria(new CuentaBancaria());
        solicitud.setFechaCreacion(EN_LA_BASE);
        solicitud.setFechaRevision(EN_LA_BASE);
        SolicitudPagoResponse respuesta = SolicitudPagoResponse.desde(solicitud, false);
        assertThat(fecha(respuesta, "fechaCreacion")).isEqualTo(DE_NOCHE);
        assertThat(fecha(respuesta, "fechaRevision")).isEqualTo(DE_NOCHE);
    }

    @Test
    void facturasDeMembresiaYDeProductos() {
        assertThat(fecha(FacturaMembresiaResponse.builder()
                .fechaTransaccion(FechaNegocio.enElGimnasio(EN_LA_BASE)).build(), "fechaTransaccion")).isEqualTo(DE_NOCHE);
        assertThat(fecha(VentaProductoResponse.builder()
                .fechaCreacion(FechaNegocio.enElGimnasio(EN_LA_BASE)).build(), "fechaCreacion")).isEqualTo(DE_NOCHE);
    }

    @Test
    void sinFechaSigueSinFecha() {
        assertThat(FechaNegocio.enElGimnasio(null)).isNull();
    }

    private String fecha(Object respuesta, String campo) {
        return json.valueToTree(respuesta).get(campo).asString();
    }
}
