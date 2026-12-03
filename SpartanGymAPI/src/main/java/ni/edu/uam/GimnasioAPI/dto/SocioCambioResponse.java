package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.models.SocioCambio;

import java.time.Instant;
import java.util.List;

/** HU-08 CA3: quién editó al socio, cuándo y qué campos. */
public record SocioCambioResponse(Instant fecha, String actorEmail, List<String> campos) {

    public static SocioCambioResponse de(SocioCambio cambio) {
        return new SocioCambioResponse(
                cambio.getFecha(),
                cambio.getActorEmail(),
                List.of(cambio.getCampos().split(",\\s*")));
    }
}
