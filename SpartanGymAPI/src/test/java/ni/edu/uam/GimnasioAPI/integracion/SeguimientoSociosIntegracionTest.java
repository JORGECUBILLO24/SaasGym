package ni.edu.uam.GimnasioAPI.integracion;

import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A quién hay que escribirle: por vencer, vencidos hace poco y quienes pagan pero dejaron de venir. */
@EnabledIfEnvironmentVariable(named = "SAASGYM_IT_DB_URL", matches = ".+")
class SeguimientoSociosIntegracionTest extends GimnasioDePruebaBase {

    private final LocalDate hoy = FechaNegocio.hoy();

    @Test
    void cadaSocioSaleEnLaListaQueLeToca() throws Exception {
        UUID porVencer = con("Por vencer", 40, 5, 1);
        UUID vencido = con("Vencido", 60, -10, 12);
        UUID ausente = con("Ausente", 60, 25, 20);
        UUID nuncaVino = con("Nunca", 60, 25, null);
        con("Al dia", 60, 25, 2);
        con("Recien inscrito", 3, 25, null);
        UUID congelado = con("Congelado", 60, 25, 20);
        jdbc.update("UPDATE socios SET congelado_desde = ?, congelado_hasta = ? WHERE usuario_id = ?", hoy, hoy.plusDays(5), congelado);
        con("Vencido viejo", 200, -90, 100);

        JsonNode listas = leer("/api/socios/seguimiento", admin);

        assertThat(ids(listas.get("porVencer"))).containsExactly(porVencer.toString());
        assertThat(ids(listas.get("vencidos"))).containsExactly(vencido.toString());
        assertThat(ids(listas.get("sinVenir"))).containsExactly(nuncaVino.toString(), ausente.toString());
        JsonNode uno = listas.get("sinVenir").get(1);
        assertThat(uno.get("ultimaEntrada").asString()).isEqualTo(hoy.minusDays(20).toString());
        assertThat(uno.get("vence").asString()).isEqualTo(hoy.plusDays(25).toString());
        assertThat(uno.get("plan").asString()).isEqualTo("Mensual");
    }

    @Test
    void recepcionVeSuSucursalYNadieElOtroGimnasio() throws Exception {
        UUID delCentro = con("Centro", 40, 5, 1);
        UUID delNorte = con("Norte", 40, 5, 1);
        jdbc.update("UPDATE socios SET sucursal_id = ? WHERE usuario_id = ?", norte, delNorte);

        assertThat(ids(leer("/api/socios/seguimiento", recepcion).get("porVencer"))).containsExactly(delCentro.toString());
        assertThat(ids(leer("/api/socios/seguimiento", admin).get("porVencer"))).hasSize(2);
        assertThat(leer("/api/socios/seguimiento", crearCuenta(crearGimnasio(), "ROLE_ADMIN")).get("porVencer").size()).isZero();
        pedir(get("/api/socios/seguimiento"), cuentaSocio.token()).andExpect(status().isForbidden());
    }

    /** Con una membresía que empezó hace tantos días, vence en tantos y entró hace tantos. */
    private UUID con(String nombre, int empezoHace, int venceEn, Integer entroHace) {
        UUID id = socio(gimnasio, centro, nombre).id();
        LocalDate vence = hoy.plusDays(venceEn);
        jdbc.update("INSERT INTO membresias_socio (gimnasio_id, socio_id, tipo_membresia_id, fecha_inicio, fecha_vencimiento, estado) VALUES (?, ?, ?, ?, ?, ?)",
                gimnasio, id, mensual, hoy.minusDays(empezoHace), vence, venceEn < 0 ? "Vencida" : "Activa");
        if (entroHace != null) {
            jdbc.update("INSERT INTO asistencias (gimnasio_id, socio_id, fecha_hora, estado_acceso) VALUES (?, ?, ?, 'Permitido')",
                    gimnasio, id, FechaNegocio.inicioEnServidor(hoy.minusDays(entroHace)).plusHours(9));
        }
        return id;
    }

    private static java.util.List<String> ids(JsonNode lista) {
        java.util.List<String> ids = new java.util.ArrayList<>();
        lista.forEach(uno -> ids.add(uno.get("id").asString()));
        return ids;
    }
}
