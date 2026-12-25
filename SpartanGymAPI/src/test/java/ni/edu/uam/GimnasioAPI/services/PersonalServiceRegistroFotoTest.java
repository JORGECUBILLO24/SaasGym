package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.RegisterPersonalRequest;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.RolRepository;
import ni.edu.uam.GimnasioAPI.repositories.SucursalRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.security.TenantContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PersonalServiceRegistroFotoTest {

    private static final UUID GIMNASIO_ID = UUID.randomUUID();

    @Mock private UsuarioRepository usuarioRepository;
    @Mock private PersonalRepository personalRepository;
    @Mock private SucursalRepository sucursalRepository;
    @Mock private RolRepository rolRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private TenantLookupService tenantLookupService;
    @Mock private AvisoCredenciales avisoCredenciales;

    @InjectMocks private PersonalService service;

    @BeforeEach
    void setTenant() {
        TenantContext.setTenant(GIMNASIO_ID);
    }

    @AfterEach
    void clearTenant() {
        TenantContext.clear();
    }

    @Test
    void registrarPersonalValidaYGuardaLaFotoEnElUsuario() throws Exception {
        String fotoUrl = pngDataUrl();
        prepararDependencias();
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> {
            Usuario usuario = invocation.getArgument(0);
            usuario.setId(UUID.randomUUID());
            return usuario;
        });
        when(personalRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        RegisterPersonalRequest request = request(fotoUrl);
        UUID sucursal = UUID.randomUUID();
        request.setSucursalId(sucursal);
        when(sucursalRepository.findById(sucursal))
                .thenReturn(Optional.of(new ni.edu.uam.GimnasioAPI.models.Sucursal()));

        service.registrarPersonal(request);

        ArgumentCaptor<Usuario> usuario = ArgumentCaptor.forClass(Usuario.class);
        verify(usuarioRepository).save(usuario.capture());
        assertEquals(fotoUrl, usuario.getValue().getFotoUrl());
    }

    @Test
    void registrarPersonalRechazaUnaFotoInvalidaAntesDeGuardar() {
        RegisterPersonalRequest request = request("https://ejemplo.com/foto.png");

        assertThrows(ReglaNegocioException.class, () -> service.registrarPersonal(request));

        verifyNoInteractions(usuarioRepository, personalRepository);
    }

    private void prepararDependencias() {
        Rol rol = new Rol();
        rol.setNombre("ROLE_ENTRENADOR");
        when(tenantLookupService.correoUsuarioEnUso("entrenador@ejemplo.com")).thenReturn(false);
        when(rolRepository.findByNombre("ROLE_ENTRENADOR")).thenReturn(Optional.of(rol));
        when(passwordEncoder.encode("Temporal123!")).thenReturn("hash");
    }

    private RegisterPersonalRequest request(String fotoUrl) {
        RegisterPersonalRequest request = new RegisterPersonalRequest();
        request.setEmail("entrenador@ejemplo.com");
        request.setPassword("Temporal123!");
        request.setNombres("Ana");
        request.setApellidos("Prueba");
        request.setRol("ROLE_ENTRENADOR");
        request.setFotoUrl(fotoUrl);
        return request;
    }

    private String pngDataUrl() throws Exception {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return "data:image/png;base64," + Base64.getEncoder().encodeToString(output.toByteArray());
    }
}
