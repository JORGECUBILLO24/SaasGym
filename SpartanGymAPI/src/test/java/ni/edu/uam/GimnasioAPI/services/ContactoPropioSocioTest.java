package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.ContactoSocioRequest;
import ni.edu.uam.GimnasioAPI.exceptions.AccesoDenegadoException;
import ni.edu.uam.GimnasioAPI.exceptions.ConflictoException;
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

/**
 * HU-37: el socio cambia su propio contacto (correo, teléfono y dirección) desde la app.
 * Reusa las reglas de HU-08: correo único en la plataforma, cierre de sesiones si cambia el
 * correo y constancia de quién y cuándo. Nombre y cédula siguen siendo cosa de recepción.
 */
class ContactoPropioSocioTest {

    private static final String CORREO = "ana@ejemplo.com";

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
    private final UsernamePasswordAuthenticationToken auth =
            new UsernamePasswordAuthenticationToken(CORREO, "", List.of());
    private Usuario cuenta;
    private Socio socio;

    @BeforeEach
    void preparar() {
        cuenta = new Usuario();
        cuenta.setId(socioId);
        cuenta.setEmail(CORREO);
        cuenta.setAuthVersion(2);
        socio = new Socio();
        socio.setUsuarioId(socioId);
        socio.setUsuario(cuenta);
        socio.setNombres("Ana");
        socio.setApellidos("López");
        socio.setTelefono("+505 8888 0000");
        socio.setCedula("0010101900001A");
        when(usuarios.findByEmailIgnoreCase(CORREO)).thenReturn(Optional.of(cuenta));
        when(socios.findById(socioId)).thenReturn(Optional.of(socio));
    }

    @Test
    void elSocioCambiaTelefonoYDireccionYQuedaComoAutorDelCambio() {
        servicio.actualizarContactoPropio(new ContactoSocioRequest(CORREO, "+505 8888 1111", "Del parque 2c al sur", null), auth);

        assertThat(socio.getTelefono()).isEqualTo("+505 8888 1111");
        assertThat(socio.getDireccion()).isEqualTo("Del parque 2c al sur");
        assertThat(socio.getNombres()).isEqualTo("Ana");
        assertThat(socio.getCedula()).isEqualTo("0010101900001A");
        ArgumentCaptor<SocioCambio> cambio = ArgumentCaptor.forClass(SocioCambio.class);
        verify(cambios).save(cambio.capture());
        assertThat(cambio.getValue().getActorId()).isEqualTo(socioId);
        assertThat(cambio.getValue().getActorEmail()).isEqualTo(CORREO);
        assertThat(cambio.getValue().getCampos()).isEqualTo("teléfono, dirección");
        assertThat(cuenta.getAuthVersion()).isEqualTo(2);
    }

    @Test
    void cambiarSuCorreoVerificaQueSeaUnicoYCierraSusSesiones() {
        when(tenants.correoUsuarioEnUso("ana.nueva@ejemplo.com")).thenReturn(false);

        servicio.actualizarContactoPropio(new ContactoSocioRequest(" Ana.Nueva@Ejemplo.com ", "+505 8888 0000", null, null), auth);

        assertThat(cuenta.getEmail()).isEqualTo("ana.nueva@ejemplo.com");
        assertThat(cuenta.getAuthVersion()).isEqualTo(3);
        ArgumentCaptor<SocioCambio> cambio = ArgumentCaptor.forClass(SocioCambio.class);
        verify(cambios).save(cambio.capture());
        // Queda el correo con el que estaba identificado al hacer el cambio.
        assertThat(cambio.getValue().getActorEmail()).isEqualTo(CORREO);
        assertThat(cambio.getValue().getActorId()).isEqualTo(socioId);
        assertThat(cambio.getValue().getCampos()).isEqualTo("correo");
    }

    @Test
    void unCorreoQueYaUsaOtraCuentaEsConflicto() {
        when(tenants.correoUsuarioEnUso("otra@ejemplo.com")).thenReturn(true);

        assertThatThrownBy(() -> servicio.actualizarContactoPropio(
                new ContactoSocioRequest("otra@ejemplo.com", "+505 8888 0000", null, null), auth))
                .isInstanceOf(ConflictoException.class);
        assertThat(cuenta.getEmail()).isEqualTo(CORREO);
        verify(cambios, never()).save(any());
    }

    @Test
    void unaCedulaAntiguaMalFormadaNoImpideCambiarElContacto() {
        socio.setCedula("123");

        servicio.actualizarContactoPropio(new ContactoSocioRequest(CORREO, "+505 8888 2222", null, null), auth);

        assertThat(socio.getTelefono()).isEqualTo("+505 8888 2222");
        assertThat(socio.getCedula()).isEqualTo("123");
    }

    @Test
    void unaCuentaQueNoEsSocioNoPuedeUsarlo() {
        when(socios.findById(socioId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> servicio.actualizarContactoPropio(
                new ContactoSocioRequest(CORREO, "+505 8888 2222", null, null), auth))
                .isInstanceOf(AccesoDenegadoException.class);
    }
}
