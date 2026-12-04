package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.TipoMembresia;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.TipoMembresiaRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class PlanSiguienteServiceTest {

    @Test
    void guardaLaEleccionDelSocioAutenticado() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        SocioRepository socios = mock(SocioRepository.class);
        TipoMembresiaRepository tipos = mock(TipoMembresiaRepository.class);
        UUID socioId = UUID.randomUUID();
        UUID gimnasioId = UUID.randomUUID();
        Usuario usuario = new Usuario();
        usuario.setId(socioId);
        Socio socio = new Socio();
        socio.setUsuarioId(socioId);
        socio.setGimnasioId(gimnasioId);
        TipoMembresia tipo = tipo(4, gimnasioId);

        when(usuarios.findByEmailIgnoreCase("socio@ejemplo.com")).thenReturn(Optional.of(usuario));
        when(socios.findById(socioId)).thenReturn(Optional.of(socio));
        when(tipos.findById(4)).thenReturn(Optional.of(tipo));
        when(socios.save(socio)).thenReturn(socio);

        PlanSiguienteService service = new PlanSiguienteService(usuarios, socios, tipos);
        var response = service.elegir("socio@ejemplo.com", 4);

        assertThat(response.tipoMembresiaId()).isEqualTo(4);
        assertThat(response.tipoMembresia()).isEqualTo("Plan 4");
        assertThat(socio.getTipoMembresiaSiguiente()).isSameAs(tipo);
        verify(socios).save(socio);
    }

    @Test
    void rechazaUnPlanDeOtroGimnasio() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        SocioRepository socios = mock(SocioRepository.class);
        TipoMembresiaRepository tipos = mock(TipoMembresiaRepository.class);
        UUID socioId = UUID.randomUUID();
        UUID gimnasioSocio = UUID.randomUUID();
        Usuario usuario = new Usuario();
        usuario.setId(socioId);
        Socio socio = new Socio();
        socio.setUsuarioId(socioId);
        socio.setGimnasioId(gimnasioSocio);
        TipoMembresia tipoAjeno = tipo(4, UUID.randomUUID());

        when(usuarios.findByEmailIgnoreCase("socio@ejemplo.com")).thenReturn(Optional.of(usuario));
        when(socios.findById(socioId)).thenReturn(Optional.of(socio));
        when(tipos.findById(4)).thenReturn(Optional.of(tipoAjeno));

        PlanSiguienteService service = new PlanSiguienteService(usuarios, socios, tipos);

        assertThatThrownBy(() -> service.elegir("socio@ejemplo.com", 4))
                .isInstanceOf(RecursoNoEncontradoException.class);
        verify(socios, never()).save(any());
    }

    @Test
    void cancelarLimpiaElPlanSiguiente() {
        UsuarioRepository usuarios = mock(UsuarioRepository.class);
        SocioRepository socios = mock(SocioRepository.class);
        TipoMembresiaRepository tipos = mock(TipoMembresiaRepository.class);
        UUID socioId = UUID.randomUUID();
        Usuario usuario = new Usuario();
        usuario.setId(socioId);
        Socio socio = new Socio();
        socio.setUsuarioId(socioId);
        socio.setTipoMembresiaSiguiente(tipo(4, null));
        when(usuarios.findByEmailIgnoreCase("socio@ejemplo.com")).thenReturn(Optional.of(usuario));
        when(socios.findById(socioId)).thenReturn(Optional.of(socio));

        PlanSiguienteService service = new PlanSiguienteService(usuarios, socios, tipos);
        var response = service.cancelar("socio@ejemplo.com");

        assertThat(response.tipoMembresiaId()).isNull();
        assertThat(socio.getTipoMembresiaSiguiente()).isNull();
        verify(socios).save(socio);
    }

    private TipoMembresia tipo(Integer id, UUID gimnasioId) {
        TipoMembresia tipo = new TipoMembresia();
        tipo.setId(id);
        tipo.setGimnasioId(gimnasioId);
        tipo.setNombre("Plan " + id);
        return tipo;
    }
}
