package ni.edu.uam.GimnasioAPI.dto;

import java.util.UUID;

/** Lo justo para que la plataforma elija a quién devolverle el acceso. */
public record AdministradorGimnasioResponse(UUID id, String nombre, String correo) {}
