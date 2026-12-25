package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Un viaje o una lesión: el tiempo se detiene, el socio no entra y no pierde los días. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class CongelarMembresiaIntegracionTest extends GimnasioDePruebaBase {

    private final LocalDate hoy = FechaNegocio.hoy();

    @Test
    void alCongelarNoEntraYLaFechaSeCorre() throws Exception {
        String pago = cobrar(socio, mensual, "Efectivo", admin);
        congelar(socio, hoy.plusDays(9), recepcion).andExpect(status().isOk());

        assertThat(venceLa(pago)).isEqualTo(hoy.plusDays(40));
        assertThat(entrar()).isEqualTo("Denegado");
        JsonNode ficha = leer("/api/socios/" + socio + "/ficha", recepcion);
        assertThat(ficha.get("socio").get("estadoAcceso").asString()).isEqualTo("Congelado");
        assertThat(ficha.get("socio").get("congeladoHasta").asString()).isEqualTo(hoy.plusDays(9).toString());
        assertThat(leer("/api/operacion/recepcion/inicio", recepcion).get("sociosActivos").asInt()).isZero();
        congelar(socio, hoy.plusDays(3), recepcion).andExpect(status().isConflict());
    }

    @Test
    void siVuelveAntesSoloSeLeSumanLosDiasQueFalto() throws Exception {
        String pago = cobrar(socio, mensual, "Efectivo", admin);
        congelar(socio, hoy.plusDays(9), admin).andExpect(status().isOk());
        jdbc.update("UPDATE congelaciones SET desde = ? WHERE socio_id = ?", hoy.minusDays(4), socio);
        jdbc.update("UPDATE socios SET congelado_desde = ? WHERE usuario_id = ?", hoy.minusDays(4), socio);

        mandar("/api/socios/" + socio + "/reanudar", "{}", recepcion).andExpect(status().isOk());

        // Quedaban 10 días por delante, contando hoy: se quitan.
        assertThat(venceLa(pago)).isEqualTo(hoy.plusDays(30));
        assertThat(entrar()).isEqualTo("Permitido");
        mandar("/api/socios/" + socio + "/reanudar", "{}", recepcion).andExpect(status().isConflict());
    }

    @Test
    void alPasarLaFechaVuelveAEntrarSolo() throws Exception {
        cobrar(socio, mensual, "Efectivo", admin);
        congelar(socio, hoy.plusDays(2), admin).andExpect(status().isOk());
        jdbc.update("UPDATE socios SET congelado_desde = ?, congelado_hasta = ? WHERE usuario_id = ?", hoy.minusDays(3), hoy.minusDays(1), socio);
        assertThat(entrar()).isEqualTo("Permitido");
    }

    @Test
    void anularElCobroNoLeQuitaLosDiasCongelados() throws Exception {
        String primero = cobrar(socio, mensual, "Efectivo", admin);
        String segundo = cobrar(socio, mensual, "Efectivo", admin);
        congelar(socio, hoy.plusDays(9), admin).andExpect(status().isOk());
        assertThat(venceLa(segundo)).isEqualTo(hoy.plusDays(70));

        anular("/api/pagos/" + segundo, "Cobro doble", admin).andExpect(status().isOk());

        assertThat(venceLa(primero)).isEqualTo(hoy.plusDays(40));
    }

    @Test
    void losDiasCongeladosNoRompenLaRacha() throws Exception {
        for (int hace = 16; hace > 9; hace--) {
            jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora, estado_acceso) VALUES (?, ?, ?, 'Permitido')",
                    gimnasio, socio, FechaNegocio.inicioEnServidor(hoy.minusDays(hace)).plusHours(9));
        }
        String pago = cobrar(socio, mensual, "Efectivo", admin);
        assertThat(racha()).isZero();
        jdbc.update("INSERT INTO congelaciones (gimnasio_id, socio_id, membresia_id, desde, hasta, dias) "
                + "SELECT ?, ?, id, ?, ?, 9 FROM membresias_socio WHERE pago_id = ?::uuid", gimnasio, socio, hoy.minusDays(9), hoy.minusDays(1), pago);
        assertThat(racha()).isEqualTo(7);
    }

    private int racha() throws Exception {
        return leer("/api/socios/" + socio + "/ficha", recepcion).get("racha").get("racha").asInt();
    }

    @Test
    void soloConMembresiaDeSuGimnasioYConFechaRazonable() throws Exception {
        congelar(socio, hoy.plusDays(5), admin).andExpect(status().isBadRequest());
        cobrar(socio, mensual, "Efectivo", admin);
        congelar(socio, hoy.minusDays(1), admin).andExpect(status().isBadRequest());
        congelar(socio, hoy.plusDays(400), admin).andExpect(status().isBadRequest());
        congelar(socio(gimnasio, norte, "Norte").id(), hoy.plusDays(5), recepcion).andExpect(status().isForbidden());
        Cuenta ajeno = crearCuenta(crearGimnasio(), "ROLE_ADMIN");
        congelar(socio, hoy.plusDays(5), ajeno).andExpect(status().isNotFound());
        congelar(socio, hoy.plusDays(5), cuentaSocio).andExpect(status().isForbidden());
    }

    private org.springframework.test.web.servlet.ResultActions congelar(UUID quien, LocalDate hasta, Cuenta por) throws Exception {
        return mandar("/api/socios/" + quien + "/congelar", "{\"hasta\":\"%s\",\"motivo\":\"Viaje\"}".formatted(hasta), por);
    }

    private String entrar() throws Exception {
        return json(mandar("/api/asistencias/check-in", "{\"idSocio\":\"" + socio + "\"}", recepcion).andExpect(status().isOk())).get("estado").asString();
    }
}
