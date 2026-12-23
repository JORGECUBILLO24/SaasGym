package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.ObjetivoFisicoRequest;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.ObjetivoFisicoResponse;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.ObjetivoSocioEntrenadorResponse;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.exceptions.ServicioIaNoDisponibleException;
import ni.edu.uam.GimnasioAPI.ia.AnalizadorVision;
import ni.edu.uam.GimnasioAPI.ia.CupoDiarioIa;
import ni.edu.uam.GimnasioAPI.models.ControlBiometrico;
import ni.edu.uam.GimnasioAPI.models.ObjetivoFisico;
import ni.edu.uam.GimnasioAPI.models.Rutina;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.ControlBiometricoRepository;
import ni.edu.uam.GimnasioAPI.repositories.ObjetivoFisicoRepository;
import ni.edu.uam.GimnasioAPI.repositories.RutinaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Simula el flujo: datos iniciales → objetivo → foto → lo que ve el entrenador. */
class ObjetivoFisicoServiceTest {

    private static final UUID SOCIO_ID = UUID.randomUUID();
    private static final String FOTO = "data:image/jpeg;base64,"
            + Base64.getEncoder().encodeToString(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2});

    private final AnalizadorVision analizador = mock(AnalizadorVision.class);
    private final SocioDeSesion socioDeSesion = mock(SocioDeSesion.class);
    private final ObjetivoFisicoRepository objetivos = mock(ObjetivoFisicoRepository.class);
    private final ControlBiometricoRepository controles = mock(ControlBiometricoRepository.class);
    private final RutinaRepository rutinas = mock(RutinaRepository.class);
    private final ObjectMapper json = new ObjectMapper();
    private final Authentication auth = new UsernamePasswordAuthenticationToken("socio@ejemplo.com", null, List.of());
    private ObjetivoFisicoService servicio;

    @BeforeEach
    void preparar() {
        Socio socio = new Socio();
        socio.setUsuarioId(SOCIO_ID);
        when(socioDeSesion.obtener(auth)).thenReturn(socio);
        when(analizador.estaConfigurado()).thenReturn(true);
        when(objetivos.save(any())).thenAnswer(i -> {
            ObjetivoFisico o = i.getArgument(0);
            o.setId(UUID.randomUUID());
            return o;
        });
        servicio = new ObjetivoFisicoService(analizador, new CupoDiarioIa(), socioDeSesion, objetivos, controles, rutinas, json);
    }

    private static ObjetivoFisicoRequest datos(Double cintura, String foto) {
        return new ObjetivoFisicoRequest(175.0, 80.0, 30, "MASCULINO", "MODERADA", 36.0, cintura, "ganar_musculo", foto);
    }

    @Test
    void conFotoGuardaLaEstimacionYLoQueVioLaIaPeroNoLaFoto() {
        when(analizador.analizar(anyString(), anyString(), any())).thenReturn(json.readTree("""
                {"esPersona": true, "grasaEstimadaPct": 19, "observaciones": "Buena postura, tren inferior menos desarrollado.",
                 "zonasPrioritarias": ["Piernas y glúteos", "Espalda alta"]}"""));
        ObjetivoFisicoResponse r = servicio.registrar(datos(null, FOTO), auth);

        assertThat(r.objetivo()).isEqualTo("GANAR_MUSCULO");
        assertThat(r.grasaCorporalPct()).isEqualTo(19.0);
        assertThat(r.metodoGrasa()).isEqualTo("FOTO");
        assertThat(r.brazoCm()).isEqualTo(36.0);
        assertThat(r.conFoto()).isTrue();
        assertThat(r.analisisFoto().zonasPrioritarias()).containsExactly("Piernas y glúteos", "Espalda alta");
        ArgumentCaptor<ObjetivoFisico> guardado = ArgumentCaptor.forClass(ObjetivoFisico.class);
        verify(objetivos).save(guardado.capture());
        assertThat(guardado.getValue().getAnalisisFoto()).doesNotContain("base64");
        // El peso pasa a Progreso.
        verify(controles).save(any(ControlBiometrico.class));
    }

    @Test
    void conCinturaManaLaFormulaYLaFotoQuedaComoReferencia() {
        when(analizador.analizar(anyString(), anyString(), any())).thenReturn(json.readTree(
                "{\"esPersona\": true, \"grasaEstimadaPct\": 12, \"observaciones\": \"ok\", \"zonasPrioritarias\": []}"));
        ObjetivoFisicoResponse r = servicio.registrar(datos(90.0, FOTO), auth);
        assertThat(r.metodoGrasa()).isEqualTo("RFM");
        assertThat(r.grasaFotoPct()).isEqualTo(12.0);
    }

    @Test
    void siLaFotoNoMuestraUnaPersonaSePideOtra() {
        when(analizador.analizar(anyString(), anyString(), any())).thenReturn(json.readTree(
                "{\"esPersona\": false, \"observaciones\": \"Toma la foto de cuerpo entero.\"}"));
        assertThatThrownBy(() -> servicio.registrar(datos(null, FOTO), auth))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("cuerpo entero");
        verify(objetivos, never()).save(any());
    }

    @Test
    void siLaIaFallaSeCalculaConLasMedidas() {
        when(analizador.analizar(anyString(), anyString(), any())).thenThrow(new ServicioIaNoDisponibleException("caída"));
        ObjetivoFisicoResponse r = servicio.registrar(datos(null, FOTO), auth);
        assertThat(r.metodoGrasa()).isEqualTo("IMC");
        assertThat(r.conFoto()).isFalse();
        assertThat(r.avisos()).anyMatch(a -> a.contains("La IA no respondió"));
    }

    @Test
    void datosInvalidosNoGastanIa() {
        assertThatThrownBy(() -> servicio.registrar(new ObjetivoFisicoRequest(175.0, 80.0, 30, "MASCULINO", "MODERADA",
                null, null, "volar", FOTO), auth)).hasMessageContaining("objetivo");
        assertThatThrownBy(() -> servicio.registrar(new ObjetivoFisicoRequest(null, 80.0, 30, "MASCULINO", "MODERADA",
                null, null, "BAJAR_PESO", FOTO), auth)).hasMessageContaining("altura");
        verify(analizador, never()).analizar(anyString(), anyString(), any());
    }

    @Test
    void elEntrenadorVeSiYaLeDioRutinaDespuesDelObjetivo() {
        ObjetivoFisico o = new ObjetivoFisico();
        o.setId(UUID.randomUUID());
        o.setFecha(LocalDateTime.now().minusDays(1));
        o.setObjetivo("BAJAR_PESO");
        o.setAlturaCm(170.0); o.setPesoKg(90.0); o.setEdad(35); o.setSexo("FEMENINO"); o.setActividad("LIGERA");
        o.setCinturaCm(95.0); o.setImc(31.1); o.setCategoriaImc("Obesidad grado I"); o.setGrasaCorporalPct(40.2);
        o.setMetodoGrasa("RFM"); o.setCategoriaGrasa("Elevado"); o.setMasaMagraKg(53.8); o.setMetabolismoBasalKcal(1600);
        o.setGastoDiarioKcal(2200); o.setCaloriasObjetivoKcal(1870); o.setProteinaG(144); o.setCarbohidratosG(150); o.setGrasasG(52);
        when(objetivos.findFirstBySocioIdOrderByFechaDesc(SOCIO_ID)).thenReturn(Optional.of(o));

        Rutina vieja = new Rutina();
        vieja.setFechaAsignacion(LocalDateTime.now().minusDays(10));
        when(rutinas.findBySocioUsuarioIdOrderByFechaAsignacionDesc(eq(SOCIO_ID))).thenReturn(List.of(vieja));
        ObjetivoSocioEntrenadorResponse antes = servicio.paraEntrenador(SOCIO_ID);
        assertThat(antes.rutinaAsignada()).isFalse();
        assertThat(antes.objetivo().grasaCorporalPct()).isEqualTo(40.2);
        assertThat(antes.objetivo().pesoSaludableMinKg()).isEqualTo(53.5);
        assertThat(antes.objetivo().riesgoCintura()).isEqualTo("Riesgo aumentado");

        // Un registro viejo que hoy no pasaría la validación (IMC imposible) se sigue leyendo.
        o.setPesoKg(233.0);
        o.setImc(85.6);
        assertThat(servicio.paraEntrenador(SOCIO_ID).objetivo().pesoKg()).isEqualTo(233.0);

        Rutina nueva = new Rutina();
        nueva.setFechaAsignacion(LocalDateTime.now());
        when(rutinas.findBySocioUsuarioIdOrderByFechaAsignacionDesc(eq(SOCIO_ID))).thenReturn(List.of(nueva, vieja));
        assertThat(servicio.paraEntrenador(SOCIO_ID).rutinaAsignada()).isTrue();
        // La fecha sale con la hora del gimnasio, no con la del servidor.
        assertThat(String.valueOf(servicio.paraEntrenador(SOCIO_ID).fechaUltimaRutina()))
                .isEqualTo(ni.edu.uam.GimnasioAPI.util.FechaNegocio.enElGimnasio(nueva.getFechaAsignacion()).toString());
    }
}
