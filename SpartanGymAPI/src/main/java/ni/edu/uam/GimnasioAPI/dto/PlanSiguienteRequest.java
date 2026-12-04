package ni.edu.uam.GimnasioAPI.dto;

import lombok.Data;

import java.util.UUID;

@Data
public class PlanSiguienteRequest {
    private Integer tipoMembresiaId;
    // Si llega por error o manipulación, el controller verifica que sea el socio autenticado.
    private UUID socioId;
}
