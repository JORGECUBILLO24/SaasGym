package ni.edu.uam.GimnasioAPI.dto;

import lombok.Builder;
import lombok.Data;
import ni.edu.uam.GimnasioAPI.models.ControlBiometrico;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Registro de progreso. Los campos id, fechaRegistro, pesoKg y medidasNotas son los que
 * lee ControlBiometricoResponse en la app Android: no cambiarles el nombre.
 */
@Data
@Builder
public class ControlBiometricoResponse {
    private UUID id;
    private UUID socioId;
    private OffsetDateTime fechaRegistro;
    private Double pesoKg;
    private String medidasNotas;

    public static ControlBiometricoResponse desde(ControlBiometrico control) {
        return ControlBiometricoResponse.builder()
                .id(control.getId())
                .socioId(control.getSocio().getUsuarioId())
                .fechaRegistro(FechaNegocio.enElGimnasio(control.getFechaRegistro()))
                .pesoKg(control.getPesoKg())
                .medidasNotas(control.getMedidasNotas())
                .build();
    }
}
