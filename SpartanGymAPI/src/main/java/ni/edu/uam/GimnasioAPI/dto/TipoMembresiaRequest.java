package ni.edu.uam.GimnasioAPI.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class TipoMembresiaRequest {
    private String nombre;
    private Integer duracionDias;
    private BigDecimal precio;
    private String beneficios;
    /** Null: quien llama no conoce el campo y no se cambia lo guardado. */
    private Boolean incluyeComidas;
    private Boolean incluyeFotoFisico;
}
