package ni.edu.uam.GimnasioAPI.security;

import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;
import org.springframework.web.context.WebApplicationContext;

import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class ControlBiometricoSucursalTest {

    private static final UUID ID_PERSONAL = UUID.randomUUID();
    private static final UUID ID_SOCIO = UUID.randomUUID();
    private static final UUID ID_SUCURSAL_A = UUID.randomUUID();
    private static final UUID ID_SUCURSAL_B = UUID.randomUUID();

    @Autowired private WebApplicationContext contexto;
    @MockitoBean private AlcanceSucursal alcanceSucursal;
    @MockitoBean private PersonalRepository personalRepository;
    @MockitoBean private SocioRepository socioRepository;
    @MockitoBean private UsuarioRepository usuarioRepository;
    @MockitoBean private PlatformTransactionManager transactionManager;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();

        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());

        Usuario recepcionista = new Usuario();
        recepcionista.setId(ID_PERSONAL);
        Rol rolRecepcionista = new Rol();
        rolRecepcionista.setNombre("ROLE_RECEPCIONISTA");
        recepcionista.setRol(rolRecepcionista);
        when(usuarioRepository.findByEmailIgnoreCase("recepcion@ejemplo.com"))
                .thenReturn(Optional.of(recepcionista));

        Sucursal sucursalA = new Sucursal();
        sucursalA.setId(ID_SUCURSAL_A);
        Personal personal = new Personal();
        personal.setUsuarioId(ID_PERSONAL);
        personal.setSucursal(sucursalA);
        when(personalRepository.findById(ID_PERSONAL)).thenReturn(Optional.of(personal));

        Sucursal sucursalB = new Sucursal();
        sucursalB.setId(ID_SUCURSAL_B);
        Socio socio = new Socio();
        socio.setUsuarioId(ID_SOCIO);
        socio.setSucursal(sucursalB);
        when(socioRepository.findById(ID_SOCIO)).thenReturn(Optional.of(socio));

        // Deja pasar la autorización del endpoint para verificar la defensa del servicio.
        when(alcanceSucursal.puedeAtenderSocio(any(), eq(ID_SOCIO))).thenReturn(true);
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcionistaNoPuedeRegistrarProgresoDeSocioDeOtraSucursal() throws Exception {
        mockMvc.perform(post("/api/progreso")
                        .contentType("application/json")
                        .content("""
                                {"idSocio":"%s","pesoKg":70.0}
                                """.formatted(ID_SOCIO)))
                .andExpect(status().isForbidden());
    }
}
