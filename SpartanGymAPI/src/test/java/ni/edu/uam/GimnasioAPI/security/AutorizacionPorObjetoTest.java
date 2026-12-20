package ni.edu.uam.GimnasioAPI.security;

import ni.edu.uam.GimnasioAPI.dto.EstadoSocioResponse;
import ni.edu.uam.GimnasioAPI.dto.PlanSiguienteResponse;
import ni.edu.uam.GimnasioAPI.dto.SocioCambioResponse;
import ni.edu.uam.GimnasioAPI.models.Notificacion;
import ni.edu.uam.GimnasioAPI.models.Personal;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.models.Sucursal;
import ni.edu.uam.GimnasioAPI.models.Rol;
import ni.edu.uam.GimnasioAPI.models.Usuario;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionRepository;
import ni.edu.uam.GimnasioAPI.repositories.NotificacionLecturaRepository;
import ni.edu.uam.GimnasioAPI.repositories.PersonalRepository;
import ni.edu.uam.GimnasioAPI.repositories.SocioRepository;
import ni.edu.uam.GimnasioAPI.repositories.UsuarioRepository;
import ni.edu.uam.GimnasioAPI.services.AsistenciaService;
import ni.edu.uam.GimnasioAPI.services.CatalogoService;
import ni.edu.uam.GimnasioAPI.services.EdicionSocioService;
import ni.edu.uam.GimnasioAPI.services.FichaSocioService;
import ni.edu.uam.GimnasioAPI.services.PlanSiguienteService;
import ni.edu.uam.GimnasioAPI.services.SocioService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Autorización por OBJETO: no alcanza con que el rol sea válido, el usuario tiene que poder
 * ver ESE registro. Cada caso pasa por el filtro de seguridad real (no es un test unitario
 * del controller, que ignoraría @PreAuthorize).
 *
 * Los servicios están mockeados: acá solo importa si el acceso se permite o se rechaza.
 */
@SpringBootTest
class AutorizacionPorObjetoTest {

    private static final UUID ID_SOCIO = UUID.fromString("11111111-1111-1111-1111-111111111111");
    private static final UUID ID_OTRO_SOCIO = UUID.fromString("22222222-2222-2222-2222-222222222222");
    private static final UUID ID_NOTIFICACION = UUID.fromString("33333333-3333-3333-3333-333333333333");

    @Autowired private WebApplicationContext contexto;

    @MockitoBean private UsuarioRepository usuarioRepository;
    @MockitoBean private AsistenciaService asistenciaService;
    @MockitoBean private SocioService socioService;
    @MockitoBean private NotificacionRepository notificacionRepository;
    @MockitoBean private NotificacionLecturaRepository notificacionLecturaRepository;
    @MockitoBean private CatalogoService catalogoService;
    @MockitoBean private PersonalRepository personalRepository;
    @MockitoBean private SocioRepository socioRepository;
    @MockitoBean private EdicionSocioService edicionSocioService;
    @MockitoBean private FichaSocioService fichaSocioService;
    @MockitoBean private PlanSiguienteService planSiguienteService;
    // marcarLeida es @Transactional: sin esto la prueba abriría una conexión real a PostgreSQL y
    // fallaría con 500 en cualquier entorno sin esa base (como la CI). Acá solo importa la autorización.
    @MockitoBean private PlatformTransactionManager transactionManager;

    private MockMvc mockMvc;
    private Usuario socio;
    private Usuario otroSocio;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(contexto).apply(springSecurity()).build();

        socio = usuario(ID_SOCIO, "socio@ejemplo.com");
        otroSocio = usuario(ID_OTRO_SOCIO, "otro@ejemplo.com");
        when(usuarioRepository.findByEmailIgnoreCase("socio@ejemplo.com")).thenReturn(Optional.of(socio));
        when(usuarioRepository.findByEmail("socio@ejemplo.com")).thenReturn(Optional.of(socio));

        when(asistenciaService.obtenerHistorial(any())).thenReturn(List.of());
        when(socioService.consultarEstado(any())).thenReturn(new EstadoSocioResponse());
    }

    private static Usuario usuario(UUID id, String email) {
        Rol rol = new Rol();
        rol.setNombre("ROLE_SOCIO");
        Usuario usuario = new Usuario();
        usuario.setId(id);
        usuario.setEmail(email);
        usuario.setRol(rol);
        return usuario;
    }

    private Notificacion notificacion(Usuario duenio) {
        Notificacion notificacion = new Notificacion();
        notificacion.setId(ID_NOTIFICACION);
        notificacion.setUsuario(duenio);
        notificacion.setTipo("Rutina");
        notificacion.setTitulo("Nueva rutina");
        notificacion.setMensaje("Mensaje privado de otra persona");
        when(notificacionRepository.findById(ID_NOTIFICACION)).thenReturn(Optional.of(notificacion));
        when(notificacionRepository.save(any(Notificacion.class))).thenAnswer(i -> i.getArgument(0));
        return notificacion;
    }

    // ---------------- /api/asistencias/socio/{socioId}: historial de asistencias ----------------

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_noPuedeVerLasAsistenciasDeOtroSocio() throws Exception {
        mockMvc.perform(get("/api/asistencias/socio/" + ID_OTRO_SOCIO)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_siPuedeVerSusPropiasAsistencias() throws Exception {
        mockMvc.perform(get("/api/asistencias/socio/" + ID_SOCIO)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcion_veLasAsistenciasDeUnSocioDeSuSucursal() throws Exception {
        personal("recepcion@ejemplo.com", "ROLE_RECEPCIONISTA", SUCURSAL_A);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_A);
        mockMvc.perform(get("/api/asistencias/socio/" + ID_OTRO_SOCIO)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcion_noVeLasAsistenciasDeUnSocioDeOtraSucursal() throws Exception {
        personal("recepcion@ejemplo.com", "ROLE_RECEPCIONISTA", SUCURSAL_A);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_B);
        mockMvc.perform(get("/api/asistencias/socio/" + ID_OTRO_SOCIO)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@ejemplo.com", roles = "ADMIN")
    void admin_puedeVerLasAsistenciasDeCualquierSocio() throws Exception {
        mockMvc.perform(get("/api/asistencias/socio/" + ID_OTRO_SOCIO)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "entrenador@ejemplo.com", roles = "ENTRENADOR")
    void entrenador_noNecesitaElHistorialDeAsistenciasYNoLoVe() throws Exception {
        mockMvc.perform(get("/api/asistencias/socio/" + ID_OTRO_SOCIO)).andExpect(status().isForbidden());
    }

    @Test
    void sinSesion_historialDeAsistenciasDevuelve401() throws Exception {
        mockMvc.perform(get("/api/asistencias/socio/" + ID_SOCIO)).andExpect(status().isUnauthorized());
    }

    // ---------------- /api/socios/estado/{socioId} ----------------

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_noPuedeVerElEstadoDeOtroSocio() throws Exception {
        mockMvc.perform(get("/api/socios/estado/" + ID_OTRO_SOCIO)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_siPuedeVerSuPropioEstado() throws Exception {
        mockMvc.perform(get("/api/socios/estado/" + ID_SOCIO)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcionSinSucursalAsignada_veElEstadoDeCualquierSocio() throws Exception {
        personal("recepcion@ejemplo.com", "ROLE_RECEPCIONISTA", null);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_B);
        mockMvc.perform(get("/api/socios/estado/" + ID_OTRO_SOCIO)).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcion_noVeElEstadoDeUnSocioDeOtraSucursal() throws Exception {
        personal("recepcion@ejemplo.com", "ROLE_RECEPCIONISTA", SUCURSAL_A);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_B);
        mockMvc.perform(get("/api/socios/estado/" + ID_OTRO_SOCIO)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "entrenador@ejemplo.com", roles = "ENTRENADOR")
    void entrenador_puedeVerElEstadoDeSusSocios() throws Exception {
        personal("entrenador@ejemplo.com", "ROLE_ENTRENADOR", SUCURSAL_A);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_A);
        mockMvc.perform(get("/api/socios/estado/" + ID_OTRO_SOCIO)).andExpect(status().isOk());
    }

    private static final UUID SUCURSAL_A = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");
    private static final UUID SUCURSAL_B = UUID.fromString("bbbbbbbb-bbbb-bbbb-bbbb-bbbbbbbbbbbb");

    /** Personal autenticado con su rol; sucursalId null = sin sucursal asignada. */
    private void personal(String email, String rolNombre, UUID sucursalId) {
        Usuario usuario = usuario(UUID.randomUUID(), email);
        usuario.getRol().setNombre(rolNombre);
        when(usuarioRepository.findByEmailIgnoreCase(email)).thenReturn(Optional.of(usuario));
        Personal personal = new Personal();
        personal.setSucursal(sucursal(sucursalId));
        when(personalRepository.findById(usuario.getId())).thenReturn(Optional.of(personal));
    }

    private void socioEnSucursal(UUID socioId, UUID sucursalId) {
        Socio s = new Socio();
        s.setUsuarioId(socioId);
        s.setSucursal(sucursal(sucursalId));
        when(socioRepository.findById(socioId)).thenReturn(Optional.of(s));
    }

    private static Sucursal sucursal(UUID id) {
        if (id == null) return null;
        Sucursal sucursal = new Sucursal();
        sucursal.setId(id);
        return sucursal;
    }

    // ---------------- notificaciones: marcar como leída ----------------

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_noPuedeMarcarLeidaLaNotificacionDeOtro_ni_saberQueExiste() throws Exception {
        notificacion(otroSocio);

        // 404 y no 403: confirmar que el id existe ya sería filtrar información ajena.
        mockMvc.perform(patch("/api/operacion/notificaciones/" + ID_NOTIFICACION + "/leer"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_siPuedeMarcarLeidaSuPropiaNotificacion() throws Exception {
        notificacion(socio);

        mockMvc.perform(patch("/api/operacion/notificaciones/" + ID_NOTIFICACION + "/leer"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_puedeMarcarLeidaUnaNotificacionGlobal() throws Exception {
        notificacion(null);

        mockMvc.perform(patch("/api/operacion/notificaciones/" + ID_NOTIFICACION + "/leer"))
                .andExpect(status().isOk());
    }

    // ---------------- catálogo: solo el personal que arma rutinas lo modifica ----------------

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_noPuedeCrearEjerciciosNiGruposMusculares() throws Exception {
        mockMvc.perform(post("/api/catalogo/ejercicios").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/catalogo/grupos-musculares").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcion_noPuedeModificarElCatalogoDeEjercicios() throws Exception {
        mockMvc.perform(post("/api/catalogo/ejercicios").contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "entrenador@ejemplo.com", roles = "ENTRENADOR")
    void entrenador_siPuedeCrearEjercicios() throws Exception {
        mockMvc.perform(post("/api/catalogo/ejercicios").contentType("application/json").content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_siPuedeConsultarElCatalogo() throws Exception {
        mockMvc.perform(get("/api/catalogo/ejercicios")).andExpect(status().isOk());
    }
    // ---------------- HU-07: ficha del socio ----------------

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcion_veLaFichaDeUnSocioDeSuSucursal() throws Exception {
        personal("recepcion@ejemplo.com", "ROLE_RECEPCIONISTA", SUCURSAL_A);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_A);
        when(fichaSocioService.ficha(ID_OTRO_SOCIO)).thenReturn(new ni.edu.uam.GimnasioAPI.dto.FichaSocioResponse(
                ni.edu.uam.GimnasioAPI.dto.SocioResponse.builder().id(ID_OTRO_SOCIO).nombres("Ana").build(),
                null, List.of(), null));
        mockMvc.perform(get("/api/socios/" + ID_OTRO_SOCIO + "/ficha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.socio.nombres").value("Ana"))
                .andExpect(jsonPath("$.ultimasAsistencias").isArray());
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcion_noVeLaFichaDeUnSocioDeOtraSucursal() throws Exception {
        personal("recepcion@ejemplo.com", "ROLE_RECEPCIONISTA", SUCURSAL_A);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_B);
        mockMvc.perform(get("/api/socios/" + ID_OTRO_SOCIO + "/ficha")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_noVeLaFichaDeOtroSocio() throws Exception {
        mockMvc.perform(get("/api/socios/" + ID_OTRO_SOCIO + "/ficha")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "entrenador@ejemplo.com", roles = "ENTRENADOR")
    void entrenador_noVeLaFichaDeRecepcion() throws Exception {
        personal("entrenador@ejemplo.com", "ROLE_ENTRENADOR", SUCURSAL_A);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_A);
        mockMvc.perform(get("/api/socios/" + ID_OTRO_SOCIO + "/ficha")).andExpect(status().isForbidden());
    }

    // ---------------- HU-08: editar los datos de un socio ----------------

    private org.springframework.test.web.servlet.ResultActions editarOtroSocio() throws Exception {
        return mockMvc.perform(put("/api/socios/" + ID_OTRO_SOCIO).contentType("application/json")
                .content("{\"nombres\":\"Ana\",\"apellidos\":\"López\",\"email\":\"ana@ejemplo.com\"}"));
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcion_editaAUnSocioDeSuSucursal() throws Exception {
        personal("recepcion@ejemplo.com", "ROLE_RECEPCIONISTA", SUCURSAL_A);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_A);
        editarOtroSocio().andExpect(status().isOk());
        // La fecha sale como instante ISO con zona (Z): la web la muestra en hora local.
        when(edicionSocioService.historial(ID_OTRO_SOCIO)).thenReturn(List.of(new SocioCambioResponse(
                java.time.Instant.parse("2026-12-03T22:30:00Z"), "recepcion@ejemplo.com", List.of("teléfono"))));
        mockMvc.perform(get("/api/socios/" + ID_OTRO_SOCIO + "/cambios"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].fecha").value("2026-12-03T22:30:00Z"))
                .andExpect(jsonPath("$[0].campos[0]").value("teléfono"));
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcion_noEditaAUnSocioDeOtraSucursal() throws Exception {
        personal("recepcion@ejemplo.com", "ROLE_RECEPCIONISTA", SUCURSAL_A);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_B);
        editarOtroSocio().andExpect(status().isForbidden());
        mockMvc.perform(get("/api/socios/" + ID_OTRO_SOCIO + "/cambios")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@ejemplo.com", roles = "ADMIN")
    void admin_editaACualquierSocio() throws Exception {
        personal("admin@ejemplo.com", "ROLE_ADMIN", null);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_B);
        editarOtroSocio().andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "entrenador@ejemplo.com", roles = "ENTRENADOR")
    void entrenador_noEditaDatosDeSocios() throws Exception {
        personal("entrenador@ejemplo.com", "ROLE_ENTRENADOR", SUCURSAL_A);
        socioEnSucursal(ID_OTRO_SOCIO, SUCURSAL_A);
        editarOtroSocio().andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_noUsaElEditorDeRecepcion() throws Exception {
        editarOtroSocio().andExpect(status().isForbidden());
        mockMvc.perform(put("/api/socios/" + ID_SOCIO).contentType("application/json").content("{}"))
                .andExpect(status().isForbidden());
    }

    // ---------------- HU-37: el socio cambia su propio contacto ----------------

    private org.springframework.test.web.servlet.ResultActions cambiarMiContacto() throws Exception {
        return mockMvc.perform(put("/api/socios/me/contacto").contentType("application/json")
                .content("{\"email\":\"socio@ejemplo.com\",\"telefono\":\"+505 8888 1111\"}"));
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socio_cambiaSuPropioContacto() throws Exception {
        cambiarMiContacto().andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void personal_noUsaElEndpointDelSocio() throws Exception {
        personal("recepcion@ejemplo.com", "ROLE_RECEPCIONISTA", SUCURSAL_A);
        cambiarMiContacto().andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socioEligeSuPlanSiguiente() throws Exception {
        when(planSiguienteService.elegir("socio@ejemplo.com", 7))
                .thenReturn(new PlanSiguienteResponse(7, "Plan Plus"));

        mockMvc.perform(put("/api/socios/me/plan-siguiente")
                        .contentType("application/json")
                        .content("{\"tipoMembresiaId\":7}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tipoMembresiaId").value(7))
                .andExpect(jsonPath("$.tipoMembresia").value("Plan Plus"));

        verify(planSiguienteService).elegir("socio@ejemplo.com", 7);
    }

    @Test
    @WithMockUser(username = "socio@ejemplo.com", roles = "SOCIO")
    void socioNoPuedeCambiarLaEleccionDeOtroSocio() throws Exception {
        mockMvc.perform(put("/api/socios/me/plan-siguiente")
                        .contentType("application/json")
                        .content("{\"tipoMembresiaId\":7,\"socioId\":\"" + ID_OTRO_SOCIO + "\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "recepcion@ejemplo.com", roles = "RECEPCIONISTA")
    void recepcionNoPuedeModificarElPlanSiguienteDeUnSocio() throws Exception {
        mockMvc.perform(put("/api/socios/me/plan-siguiente")
                        .contentType("application/json")
                        .content("{\"tipoMembresiaId\":7}"))
                .andExpect(status().isForbidden());
    }
}
