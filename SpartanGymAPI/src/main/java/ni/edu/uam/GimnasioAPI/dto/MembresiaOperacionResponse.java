package ni.edu.uam.GimnasioAPI.dto;

import ni.edu.uam.GimnasioAPI.models.MembresiaSocio;

import java.time.LocalDate;
import java.util.UUID;

public record MembresiaOperacionResponse(
        UUID id,
        UUID socioId,
        String socio,
        String tipoMembresia,
        LocalDate fechaInicio,
        LocalDate fechaVencimiento,
        String estado,
        UUID pagoId
) {
    public static MembresiaOperacionResponse desde(MembresiaSocio membresia) {
        return new MembresiaOperacionResponse(
                membresia.getId(),
                membresia.getSocio().getUsuarioId(),
                membresia.getSocio().getNombres() + " " + membresia.getSocio().getApellidos(),
                membresia.getTipoMembresia().getNombre(),
                membresia.getFechaInicio(),
                membresia.getFechaVencimiento(),
                membresia.getEstado(),
                membresia.getPago() != null ? membresia.getPago().getId() : null
        );
    }
}
