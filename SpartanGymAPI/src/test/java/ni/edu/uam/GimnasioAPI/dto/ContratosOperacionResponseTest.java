package ni.edu.uam.GimnasioAPI.dto;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.json.JsonTest;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@JsonTest
class ContratosOperacionResponseTest {

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void dtoDeNotificacionGlobalConservaCamposDeLaEntidadIncluidoUsuarioNulo() {
        UUID gimnasioId = UUID.randomUUID();
        NotificacionGlobalResponse response = new NotificacionGlobalResponse(
                UUID.randomUUID(), gimnasioId, null, "General", "Aviso", "Mensaje", false, null
        );

        JsonNode json = objectMapper.valueToTree(response);

        assertThat(json.size()).isEqualTo(8);
        assertThat(json.get("gimnasioId").asString()).isEqualTo(gimnasioId.toString());
        assertThat(json.has("usuario")).isTrue();
        assertThat(json.get("usuario").isNull()).isTrue();
        assertThat(json.has("fechaCreacion")).isTrue();
        assertThat(json.get("fechaCreacion").isNull()).isTrue();
    }

    @Test
    void dtoDePagoYMembresiaConservanLosCamposQueAntesSeProyectabanEnMapas() {
        PagoOperacionResponse pago = new PagoOperacionResponse(
                UUID.randomUUID(), UUID.randomUUID(), "Ana Pérez", null, "Efectivo", "Pagado", null,
                null, null, null, null, null
        );
        MembresiaOperacionResponse membresia = new MembresiaOperacionResponse(
                UUID.randomUUID(), UUID.randomUUID(), "Ana Pérez", "Mensual", null, null, "Pendiente", null
        );

        JsonNode pagoJson = objectMapper.valueToTree(pago);
        JsonNode membresiaJson = objectMapper.valueToTree(membresia);

        assertThat(pagoJson.size()).isEqualTo(12);
        assertThat(pagoJson.has("fechaTransaccion")).isTrue();
        assertThat(membresiaJson.size()).isEqualTo(8);
        assertThat(membresiaJson.has("pagoId")).isTrue();
        assertThat(membresiaJson.get("pagoId").isNull()).isTrue();
    }
}
