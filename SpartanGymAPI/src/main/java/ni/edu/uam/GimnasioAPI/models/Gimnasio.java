package ni.edu.uam.GimnasioAPI.models;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import org.hibernate.annotations.DynamicUpdate;

import java.time.LocalDateTime;
import java.util.UUID;

// Guarda solo lo que cambió: así, renombrar un gimnasio mientras la plataforma lo suspende no
// vuelve a escribir "activo" con el valor viejo.
@DynamicUpdate
@Data
@Entity
@Table(name = "gimnasios")
public class Gimnasio {

    /**
     * La fila reservada donde viven las cuentas que administran la plataforma. No es un gimnasio:
     * no tiene socios, ni sucursales, ni datos. El id lo fija la migración V24.
     */
    public static final UUID PLATAFORMA_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @Id
    private UUID id;

    @Column(name = "nombre_comercial", nullable = false, length = 150)
    private String nombreComercial;

    @Column(nullable = false, length = 255)
    private String correo;

    @Column(length = 30)
    private String telefono;

    @Column(nullable = false, length = 80)
    private String slug;

    @Column(name = "fecha_alta", nullable = false, updatable = false)
    private LocalDateTime fechaAlta;

    @Column(nullable = false)
    private Boolean activo = true;

    @JsonIgnore
    @Column(name = "es_plataforma", nullable = false, updatable = false)
    private Boolean esPlataforma = false;

    @Column(nullable = false, length = 3)
    private String moneda = "NIO";
}
