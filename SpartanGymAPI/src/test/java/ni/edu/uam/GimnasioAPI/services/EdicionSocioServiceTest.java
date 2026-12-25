package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.ActualizarSocioRequest;
import ni.edu.uam.GimnasioAPI.exceptions.CedulaDuplicadaException;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.SocioCambio;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.SocioCambioRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** HU-08: edición de los datos del socio por recepción (criterios 1, 2 y 3). Datos de prueba. */
class EdicionSocioServiceTest {

    private final SocioRepository socios = mock(SocioRepository.class);
    private final UsuarioRepository usuarios = mock(UsuarioRepository.class);
    private final SocioCambioRepository cambios = mock(SocioCambioRepository.class);
    private final TenantLookupService tenants = mock(TenantLookupService.class);
    private final SocioService socioService = mock(SocioService.class);
    private final EdicionSocioService servicio =
            new EdicionSocioService(socios, usuarios, cambios, tenants, socioService,
                    org.mockito.Mockito.mock(ni.edu.uam.GimnasioAPI.repositories.SucursalRepository.class),
                    org.mockito.Mockito.mock(ni.edu.uam.GimnasioAPI.repositories.ConversacionRepository.class));

    private final UUID socioId = UUID.randomUUID();
    private final Usuario recepcion = new Usuario();
    private final UsernamePasswordAuthenticationToken auth =
            new UsernamePasswordAuthenticationToken("recepcion@ejemplo.com", "", List.of());
    private Socio socio;

    @BeforeEach
    void preparar() {
        Usuario cuenta = new Usuario();
        cuenta.setId(socioId);
        cuenta.setEmail("ana@ejemplo.com");
        cuenta.setAuthVersion(3);
        socio = new Socio();
        socio.setUsuarioId(socioId);
        socio.setUsuario(cuenta);
        socio.setNombres("Ana");
        socio.setApellidos("López");
        socio.setTelefono("+505 8888 0000");
        socio.setCedula("0010101900001A");
        when(socios.findById(socioId)).thenReturn(Optional.of(socio));

        recepcion.setId(UUID.randomUUID());
        recepcion.setEmail("recepcion@ejemplo.com");
        when(usuarios.findByEmailIgnoreCase("recepcion@ejemplo.com")).thenReturn(Optional.of(recepcion));
    }

    private ActualizarSocioRequest datos(String email, String telefono, String direccion, String cedula) {
        return new ActualizarSocioRequest("Ana", "López", email, telefono, direccion, cedula);
    }

    @Test
    void recepcionActualizaTelefonoYDireccionYQuedaRegistradoQuienYQue() {
        servicio.actualizar(socioId, datos("ana@ejemplo.com", " +505 8888 1111 ", "Del parque 2c al sur", "0010101900001A"), auth);

        assertThat(socio.getTelefono()).isEqualTo("+505 8888 1111");
        assertThat(socio.getDireccion()).isEqualTo("Del parque 2c al sur");
        ArgumentCaptor<SocioCambio> cambio = ArgumentCaptor.forClass(SocioCambio.class);
        verify(cambios).save(cambio.capture());
        assertThat(cambio.getValue().getSocioId()).isEqualTo(socioId);
        assertThat(cambio.getValue().getActorId()).isEqualTo(recepcion.getId());
        assertThat(cambio.getValue().getActorEmail()).isEqualTo("recepcion@ejemplo.com");
        assertThat(cambio.getValue().getCampos()).isEqualTo("teléfono, dirección");
        assertThat(cambio.getValue().getFecha()).isNotNull();
        // Solo cambió el contacto: las sesiones del socio siguen abiertas.
        assertThat(socio.getUsuario().getAuthVersion()).isEqualTo(3);
    }

    @Test
    void cambiarElCorreoVerificaQueSeaUnicoYCierraLasSesionesDelSocio() {
        when(tenants.correoUsuarioEnUso("ana.nuevo@ejemplo.com")).thenReturn(false);

        servicio.actualizar(socioId, datos(" Ana.Nuevo@Ejemplo.com ", "+505 8888 0000", null, "0010101900001A"), auth);

        assertThat(socio.getUsuario().getEmail()).isEqualTo("ana.nuevo@ejemplo.com");
        assertThat(socio.getUsuario().getAuthVersion()).isEqualTo(4);
        verify(usuarios).save(socio.getUsuario());
    }

    @Test
    void noPermiteUnCorreoQueYaUsaOtraCuenta() {
        when(tenants.correoUsuarioEnUso("otro@ejemplo.com")).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizar(socioId, datos("otro@ejemplo.com", null, null, null), auth))
                .isInstanceOf(ConflictoException.class)
                .hasMessageContaining("correo");
        assertThat(socio.getUsuario().getEmail()).isEqualTo("ana@ejemplo.com");
        verify(cambios, never()).save(any());
    }

    @Test
    void noPermiteUnaCedulaDeOtroSocio() {
        when(socios.existsByCedula("0010101900002B")).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizar(socioId, datos("ana@ejemplo.com", null, null, "001-010190-0002b"), auth))
                .isInstanceOf(CedulaDuplicadaException.class);
        verify(cambios, never()).save(any());
    }

    @Test
    void conservarSuPropioCorreoYCedulaNoCuentaComoDuplicado() {
        servicio.actualizar(socioId, datos("ANA@ejemplo.com", "+505 8888 0000", null, "001-010190-0001a"), auth);

        verify(tenants, never()).correoUsuarioEnUso(any());
        verify(socios, never()).existsByCedula(any());
        verify(cambios, never()).save(any());
    }

    @Test
    void rechazaDatosInvalidosSinGuardarNada() {
        assertThatThrownBy(() -> servicio.actualizar(socioId, datos("ana@ejemplo.com", "12ab", null, null), auth))
                .isInstanceOf(ReglaNegocioException.class)
                .hasMessageContaining("teléfono");
        assertThatThrownBy(() -> servicio.actualizar(socioId,
                new ActualizarSocioRequest(" ", "López", "ana@ejemplo.com", null, null, null), auth))
                .isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> servicio.actualizar(socioId, datos("ana@ejemplo.com", null, "x".repeat(201), null), auth))
                .isInstanceOf(ReglaNegocioException.class);
        verify(socios, never()).save(any());
        verify(cambios, never()).save(any());
    }
}
