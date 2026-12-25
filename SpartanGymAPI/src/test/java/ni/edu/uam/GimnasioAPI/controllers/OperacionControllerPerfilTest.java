package ni.edu.uam.GimnasioAPI.controllers;

import ni.edu.uam.GimnasioAPI.models.Asistencia;
import ni.edu.uam.GimnasioAPI.models.Gimnasio;
import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.AsistenciaRepository;
import ni.edu.uam.GimnasioAPI.repositories.GimnasioRepository;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.Authentication;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OperacionControllerPerfilTest {

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private SocioRepository socioRepository;
    @Mock private PersonalRepository personalRepository;
    @Mock private GimnasioRepository gimnasioRepository;
    @Mock private Authentication auth;

    private OperacionController controller;

    @BeforeEach
    void setUp() {
        controller = new OperacionController(
                usuarioRepository, socioRepository, personalRepository, gimnasioRepository,
                null, null, null, null, null, null, null, null, null);
    }

    @Test
    void asistenciasRecientes_vanConLaHoraDelGimnasio() {
        LocalDateTime enElServidor = LocalDateTime.of(2026, 12, 21, 2, 15);
        Asistencia asistencia = new Asistencia();
        asistencia.setSocio(new Socio());
        asistencia.setFechaHora(enElServidor);
        AsistenciaRepository asistencias = mock(AsistenciaRepository.class);
        AlcanceSucursal alcance = mock(AlcanceSucursal.class);
        when(auth.getName()).thenReturn("recepcion@ejemplo.com");
        when(usuarioRepository.findByEmail("recepcion@ejemplo.com")).thenReturn(Optional.of(new Usuario()));
        when(asistencias.findTop50ByOrderByFechaHoraDesc()).thenReturn(List.of(asistencia));
        when(alcance.sucursalRestringida(any())).thenReturn(Optional.empty());

        var filas = new OperacionController(usuarioRepository, socioRepository, personalRepository, gimnasioRepository,
                null, null, asistencias, null, null, null, null, null, alcance).asistenciasRecientes(auth).getBody();

        assertEquals(FechaNegocio.enElGimnasio(enElServidor), filas.get(0).get("fechaHora"));
    }

    @Test
    void perfilActual_devuelveGimnasioYSucursalAsignados() {
        UUID usuarioId = UUID.randomUUID();
        UUID gimnasioId = UUID.randomUUID();
        Usuario usuario = new Usuario();
        usuario.setId(usuarioId);
        usuario.setEmail("recepcion@ejemplo.com");
        usuario.setActivo(true);
        Rol rol = new Rol();
        rol.setNombre("ROLE_RECEPCIONISTA");
        usuario.setRol(rol);

        Personal personal = new Personal();
        personal.setGimnasioId(gimnasioId);
        personal.setNombres("Ana");
        personal.setApellidos("Rojas");
        Sucursal sucursal = new Sucursal();
        sucursal.setNombre("Sucursal Centro");
        personal.setSucursal(sucursal);

        Gimnasio gimnasio = new Gimnasio();
        gimnasio.setNombreComercial("Spartan Gym");

        when(auth.getName()).thenReturn(usuario.getEmail());
        when(usuarioRepository.findByEmail(usuario.getEmail())).thenReturn(Optional.of(usuario));
        when(socioRepository.findById(usuarioId)).thenReturn(Optional.empty());
        when(personalRepository.findById(usuarioId)).thenReturn(Optional.of(personal));
        when(gimnasioRepository.findById(gimnasioId)).thenReturn(Optional.of(gimnasio));

        var response = controller.perfilActual(auth);

        assertEquals("Spartan Gym", response.getBody().get("gimnasio"));
        assertEquals("Sucursal Centro", response.getBody().get("sucursal"));
    }
}
