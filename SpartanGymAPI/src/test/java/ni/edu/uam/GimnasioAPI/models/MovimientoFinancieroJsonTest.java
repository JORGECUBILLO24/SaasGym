package ni.edu.uam.GimnasioAPI.models;

import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;

class MovimientoFinancieroJsonTest {

    /**
     * La base guarda la hora del servidor, que en Render es UTC. Sin zona, la web la tomaba por hora de
     * Nicaragua, y lo cobrado desde las 6 de la tarde salía con la fecha del día siguiente.
     */
    @Test
    void laFechaSaleComoInstanteYNoComoHoraSinZona() {
        LocalDateTime enElServidor = LocalDateTime.of(2026, 12, 1, 1, 30);
        MovimientoFinanciero movimiento = new MovimientoFinanciero();
        movimiento.setFechaTransaccion(enElServidor);

        JsonNode json = JsonMapper.builder().build().valueToTree(movimiento);

        assertThat(json.get("fechaTransaccion").asString())
                .isEqualTo(enElServidor.atZone(ZoneId.systemDefault()).toInstant().toString()).endsWith("Z");
        assertThat(json.propertyNames()).containsExactlyInAnyOrder("gimnasioId", "id", "concepto", "monto", "tipo", "metodo",
                "categoria", "usuario", "sucursal", "fechaTransaccion");
    }
}
