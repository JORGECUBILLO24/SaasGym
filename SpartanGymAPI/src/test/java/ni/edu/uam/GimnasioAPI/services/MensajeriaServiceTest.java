package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.ConversacionDtos;
import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.*;
import ni.edu.uam.GimnasioAPI.repositories.*;
import ni.edu.uam.GimnasioAPI.security.AlcanceSucursal;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MensajeriaServiceTest {
    @Mock ConversacionRepository conversacionRepository;
    @Mock MensajeConversacionRepository mensajeRepository;
    @Mock SocioRepository socioRepository;
    @Mock PersonalRepository personalRepository;
    @Mock UsuarioRepository usuarioRepository;
    @Mock SocioDeSesion socioDeSesion;
    @Mock AlcanceSucursal alcanceSucursal;
    @InjectMocks MensajeriaService service;

    @Test
    void unSocioNoAccedeAUnaConversacionAjena() {
        Usuario socio = usuario("ROLE_SOCIO");
        Usuario otroSocio = usuario("ROLE_SOCIO");
        Usuario entrenador = usuario("ROLE_ENTRENADOR");
        Conversacion conversacion = conversacion(otroSocio, entrenador);
        Authentication auth = new UsernamePasswordAuthenticationToken(socio.getEmail(), "token");
        when(usuarioRepository.findByEmailIgnoreCase(socio.getEmail())).thenReturn(Optional.of(socio));
        when(conversacionRepository.findById(conversacion.getId())).thenReturn(Optional.of(conversacion));

        assertThrows(RecursoNoEncontradoException.class,
                () -> service.mensajes(conversacion.getId(), null, auth));
    }

    @Test
    void unaConversacionInactivaNoAceptaMensajes() {
        Usuario socio = usuario("ROLE_SOCIO");
        Usuario entrenador = usuario("ROLE_ENTRENADOR");
        Conversacion conversacion = conversacion(socio, entrenador);
        conversacion.setActiva(false);
        Authentication auth = new UsernamePasswordAuthenticationToken(socio.getEmail(), "token");
        when(usuarioRepository.findByEmailIgnoreCase(socio.getEmail())).thenReturn(Optional.of(socio));
        when(conversacionRepository.findById(conversacion.getId())).thenReturn(Optional.of(conversacion));

        assertThrows(AccesoDenegadoException.class,
                () -> service.enviar(conversacion.getId(),
                        new ConversacionDtos.EnviarMensajeRequest("hola"), auth));
    }

    @Test
    void cambiarEntrenadorCierraLaConversacionActiva() {
        Usuario actor = usuario("ROLE_ADMIN");
        Usuario anterior = usuario("ROLE_ENTRENADOR");
        Usuario nuevo = usuario("ROLE_ENTRENADOR");
        Socio socio = new Socio();
        socio.setUsuarioId(UUID.randomUUID());
        socio.setUsuario(actor);
        Personal entrenadorAnterior = personal(anterior);
        Personal entrenadorNuevo = personal(nuevo);
        socio.setEntrenadorAsignado(entrenadorAnterior);
        Conversacion activa = conversacion(socio.getUsuario(), nuevo);
        activa.setSocio(socio);
        activa.setEntrenador(entrenadorAnterior);

        Authentication auth = new UsernamePasswordAuthenticationToken(actor.getEmail(), "token");
        when(usuarioRepository.findByEmailIgnoreCase(actor.getEmail())).thenReturn(Optional.of(actor));
        when(socioRepository.findById(socio.getUsuarioId())).thenReturn(Optional.of(socio));
        when(personalRepository.findById(nuevo.getId())).thenReturn(Optional.of(entrenadorNuevo));
        when(alcanceSucursal.alcanzaSocio(actor, socio)).thenReturn(true);
        when(alcanceSucursal.alcanza(actor, null)).thenReturn(true);
        when(conversacionRepository.findBySocio_UsuarioIdAndActivaTrue(socio.getUsuarioId()))
                .thenReturn(Optional.of(activa));

        service.asignarEntrenador(socio.getUsuarioId(),
                new ConversacionDtos.AsignarEntrenadorRequest(nuevo.getId()), auth);

        assert !activa.getActiva();
        verify(conversacionRepository).save(activa);
        verify(socioRepository).save(socio);
    }

    private Usuario usuario(String rol) {
        Usuario u = new Usuario();
        u.setId(UUID.randomUUID());
        u.setEmail("user-" + u.getId() + "@ejemplo.com");
        u.setActivo(true);
        Rol r = new Rol();
        r.setNombre("ROLE_" + rol.replace("ROLE_", ""));
        u.setRol(r);
        return u;
    }

    private Personal personal(Usuario usuario) {
        Personal p = new Personal();
        p.setUsuario(usuario);
        p.setUsuarioId(usuario.getId());
        p.setNombres("Entrenador");
        p.setApellidos("Prueba");
        p.setSucursal(null);
        return p;
    }

    private Conversacion conversacion(Usuario socioUsuario, Usuario entrenadorUsuario) {
        Conversacion c = new Conversacion();
        c.setId(UUID.randomUUID());
        c.setActiva(true);
        Socio socio = new Socio();
        socio.setUsuarioId(socioUsuario.getId());
        socio.setUsuario(socioUsuario);
        Personal entrenador = personal(entrenadorUsuario);
        c.setSocio(socio);
        c.setEntrenador(entrenador);
        return c;
    }
}
