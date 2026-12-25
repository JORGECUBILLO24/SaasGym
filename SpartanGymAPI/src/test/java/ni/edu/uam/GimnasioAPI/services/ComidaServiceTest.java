package ni.edu.uam.GimnasioAPI.services;

import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.AnalizarComidaRequest;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.ComidaResponse;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.IngredienteRequest;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.PropuestaComidaResponse;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.RegistrarComidaRequest;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.ResumenDiaResponse;
import ni.edu.uam.GimnasioAPI.exceptions.LimiteDiarioIaException;
import ni.edu.uam.GimnasioAPI.exceptions.PlanSinFuncionException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.exceptions.ServicioIaNoDisponibleException;
import ni.edu.uam.GimnasioAPI.ia.AnalizadorVision;
import ni.edu.uam.GimnasioAPI.ia.CupoDiarioIa;
import ni.edu.uam.GimnasioAPI.models.ComidaRegistrada;
import ni.edu.uam.GimnasioAPI.models.ObjetivoFisico;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.nutricion.BaseNutricional;
import ni.edu.uam.GimnasioAPI.nutricion.BaseNutricional.Nutrientes100g;
import ni.edu.uam.GimnasioAPI.repositories.ComidaRegistradaRepository;
import ni.edu.uam.GimnasioAPI.repositories.ObjetivoFisicoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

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

/** Simula el flujo completo: foto de un guacamole → cantidades → calorías → barra del día. */
class ComidaServiceTest {

    private static final UUID SOCIO_ID = UUID.randomUUID();
    private static final String FOTO = "data:image/jpeg;base64,"
            + Base64.getEncoder().encodeToString(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 1, 2});
    private static final String RESPUESTA_GUACAMOLE = """
            {"esComida": true, "platillo": "Guacamole con huevo", "confianza": "MEDIA",
             "ingredientes": [
               {"nombre": "Aguacate", "nombreIngles": "avocado raw", "unidad": "G", "cantidadEstimada": 120,
                "gramosPorUnidad": 0, "pregunta": "¿Cuántos gramos de aguacate?",
                "kcal100g": 160, "proteina100g": 2, "carbohidratos100g": 8.5, "grasas100g": 14.7},
               {"nombre": "Huevo", "nombreIngles": "egg whole cooked hard-boiled", "unidad": "UNIDAD", "cantidadEstimada": 2,
                "gramosPorUnidad": 50, "pregunta": "¿Cuántos huevos?",
                "kcal100g": 155, "proteina100g": 12.6, "carbohidratos100g": 1.1, "grasas100g": 10.6},
               {"nombre": "Salsa secreta", "nombreIngles": "secret sauce", "unidad": "G", "cantidadEstimada": 20,
                "kcal100g": 9000, "proteina100g": 0, "carbohidratos100g": 10, "grasas100g": 5}
             ]}""";

    private final AnalizadorVision analizador = mock(AnalizadorVision.class);
    private final BaseNutricional base = mock(BaseNutricional.class);
    private final SocioDeSesion socioDeSesion = mock(SocioDeSesion.class);
    private final ComidaRegistradaRepository comidas = mock(ComidaRegistradaRepository.class);
    private final ObjetivoFisicoRepository objetivos = mock(ObjetivoFisicoRepository.class);
    private final CupoDiarioIa cupo = new CupoDiarioIa();
    private final FuncionesPlan funciones = mock(FuncionesPlan.class);
    private final ObjectMapper json = new ObjectMapper();
    private final Authentication auth = new UsernamePasswordAuthenticationToken("socio@ejemplo.com", null, List.of());
    private ComidaService servicio;

    @BeforeEach
    void preparar() {
        Socio socio = new Socio();
        socio.setUsuarioId(SOCIO_ID);
        when(socioDeSesion.obtener(auth)).thenReturn(socio);
        when(analizador.estaConfigurado()).thenReturn(true);
        when(base.buscar(anyString())).thenReturn(Optional.empty());
        when(base.buscar("avocado raw")).thenReturn(Optional.of(new Nutrientes100g(167, 1.96, 8.64, 15.4, "Avocados, raw (USDA 171706)")));
        when(base.buscar("egg whole cooked hard-boiled")).thenReturn(Optional.of(new Nutrientes100g(155, 12.6, 1.12, 10.6, "Egg (USDA 173424)")));
        when(comidas.save(any())).thenAnswer(i -> {
            ComidaRegistrada c = i.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });
        when(objetivos.findFirstBySocioIdOrderByFechaDesc(SOCIO_ID)).thenReturn(Optional.empty());
        servicio = new ComidaService(analizador, base, cupo, socioDeSesion, comidas, objetivos, funciones);
        when(funciones.comidas(SOCIO_ID)).thenReturn(true);
    }

    @Test
    void siElPlanNoLaIncluyeNoSeAnalizaNiSeGuarda_peroElDiarioSeSigueViendo() {
        when(funciones.comidas(SOCIO_ID)).thenReturn(false);
        doThrow(new PlanSinFuncionException("no incluida")).when(funciones).exigirComidas(SOCIO_ID);

        assertThatThrownBy(() -> servicio.analizar(new AnalizarComidaRequest(FOTO), auth)).isInstanceOf(PlanSinFuncionException.class);
        assertThatThrownBy(() -> servicio.registrar(null, auth)).isInstanceOf(PlanSinFuncionException.class);
        verify(analizador, never()).analizar(anyString(), anyString(), any());
        verify(comidas, never()).save(any());

        ResumenDiaResponse dia = servicio.resumen(null, auth);
        assertThat(dia.incluidaEnPlan()).isFalse();
        assertThat(dia.iaDisponible()).isFalse();
    }

    private void iaResponde(String respuesta) {
        when(analizador.analizar(anyString(), anyString(), any())).thenReturn(json.readTree(respuesta));
    }

    @Test
    void laFotoDaNombreIngredientesYPreguntasConValoresDeUsda() {
        iaResponde(RESPUESTA_GUACAMOLE);
        PropuestaComidaResponse p = servicio.analizar(new AnalizarComidaRequest(FOTO), auth);

        assertThat(p.nombreSugerido()).isEqualTo("Guacamole con huevo");
        assertThat(p.ingredientes()).hasSize(3);
        var aguacate = p.ingredientes().get(0);
        assertThat(aguacate.fuente()).isEqualTo("USDA");
        assertThat(aguacate.kcal100g()).isEqualTo(167.0);
        assertThat(aguacate.pregunta()).isEqualTo("¿Cuántos gramos de aguacate?");
        var huevo = p.ingredientes().get(1);
        assertThat(huevo.unidad()).isEqualTo("UNIDAD");
        assertThat(huevo.cantidadEstimada()).isEqualTo(2);
        assertThat(huevo.gramosPorUnidad()).isEqualTo(50);
        // Sin coincidencia en USDA: estimación de la IA, acotada a un máximo creíble.
        var salsa = p.ingredientes().get(2);
        assertThat(salsa.fuente()).isEqualTo("ESTIMADO");
        assertThat(salsa.kcal100g()).isEqualTo(900);
        assertThat(p.analisisRestantesHoy()).isEqualTo(14);
        verify(comidas, never()).save(any());
    }

    @Test
    void siLaIaNoNombraElPlatoSeNombraConLoQueAnalizo() {
        iaResponde(RESPUESTA_GUACAMOLE.replace("Guacamole con huevo", "Comida"));
        assertThat(servicio.analizar(new AnalizarComidaRequest(FOTO), auth).nombreSugerido())
                .isEqualTo("Aguacate, huevo y salsa secreta");
    }

    @Test
    void conLasCantidadesConfirmadasCalculaLasCaloriasConUsda() {
        // El socio pesó 150 g de aguacate y usó 3 huevos.
        RegistrarComidaRequest pedido = new RegistrarComidaRequest("Guacamole con huevo", true, true, List.of(
                new IngredienteRequest("Aguacate", "avocado raw", "G", 150.0, null, 999.0, 0.0, 0.0, 0.0),
                new IngredienteRequest("Huevo", "egg whole cooked hard-boiled", "UNIDAD", 3.0, 50.0, null, null, null, null)));
        ComidaResponse r = servicio.registrar(pedido, auth);

        // 150 g × 167/100 = 250,5 ; 150 g de huevo × 155/100 = 232,5 → 483
        assertThat(r.caloriasKcal()).isEqualTo(483);
        assertThat(r.ingredientes()).extracting("fuente").containsOnly("USDA");
        assertThat(r.ingredientes().get(1).gramos()).isEqualTo(150.0);
        assertThat(r.proteinaG()).isEqualTo(Math.round((1.5 * 1.96 + 1.5 * 12.6) * 10) / 10.0);
        assertThat(r.pesada()).isTrue();
        assertThat(r.nombre()).isEqualTo("Guacamole con huevo");
        assertThat(r.aportePct()).isNull();
    }

    @Test
    void sinCoincidenciaUsaLaEstimacionYSinEstimacionLoRechaza() {
        ComidaResponse r = servicio.registrar(new RegistrarComidaRequest("Salsa", false, true, List.of(
                new IngredienteRequest("Salsa", "secret sauce", "G", 50.0, null, 80.0, 1.0, 10.0, 4.0))), auth);
        assertThat(r.caloriasKcal()).isEqualTo(40);
        assertThat(r.ingredientes().get(0).fuente()).isEqualTo("ESTIMADO");

        assertThatThrownBy(() -> servicio.registrar(new RegistrarComidaRequest("X", false, false, List.of(
                new IngredienteRequest("Raro", "unknown", "G", 50.0, null, null, null, null, null))), auth))
                .isInstanceOf(ReglaNegocioException.class).hasMessageContaining("Raro");
    }

    @Test
    void validaCantidades() {
        assertThatThrownBy(() -> servicio.registrar(new RegistrarComidaRequest("A", true, true, List.of(
                new IngredienteRequest("Aguacate", "avocado raw", "G", 0.0, null, null, null, null, null))), auth))
                .hasMessageContaining("gramos de aguacate");
        assertThatThrownBy(() -> servicio.registrar(new RegistrarComidaRequest("A", true, true, List.of(
                new IngredienteRequest("Huevo", "egg", "UNIDAD", 2.0, null, null, null, null, null))), auth))
                .hasMessageContaining("peso por pieza");
        assertThatThrownBy(() -> servicio.registrar(new RegistrarComidaRequest(" ", true, true, List.of()), auth))
                .hasMessageContaining("nombre");
    }

    @Test
    void laBarraDelDiaMideContraLaMetaYCalculaElExcedenteEnGrasa() {
        ObjetivoFisico objetivo = new ObjetivoFisico();
        objetivo.setCaloriasObjetivoKcal(2000);
        objetivo.setObjetivo("BAJAR_PESO");
        objetivo.setProteinaG(150);
        when(objetivos.findFirstBySocioIdOrderByFechaDesc(SOCIO_ID)).thenReturn(Optional.of(objetivo));
        ComidaRegistrada a = comida("Desayuno", 1500);
        ComidaRegistrada b = comida("Cena", 885);
        when(comidas.findBySocioIdAndFechaOrderByCreadoEnAsc(eq(SOCIO_ID), any())).thenReturn(List.of(a, b));

        ResumenDiaResponse r = servicio.resumen(null, auth);
        assertThat(r.metaKcal()).isEqualTo(2000);
        assertThat(r.consumidasKcal()).isEqualTo(2385);
        assertThat(r.porcentaje()).isEqualTo(119);
        assertThat(r.restantesKcal()).isEqualTo(-385);
        assertThat(r.excedenteKcal()).isEqualTo(385);
        assertThat(r.grasaExcedenteG()).isEqualTo(50.0);
        assertThat(r.comidas().get(0).aportePct()).isEqualTo(75);
    }

    @Test
    void seGuardaEnElDiaElegidoYNoEnElFuturo() {
        java.time.LocalDate ayer = ni.edu.uam.GimnasioAPI.util.FechaNegocio.hoy().minusDays(1);
        List<IngredienteRequest> aguacate = List.of(new IngredienteRequest("Aguacate", "avocado raw", "G", 100.0, null, null, null, null, null));
        assertThat(servicio.registrar(new RegistrarComidaRequest("Cena", true, true, aguacate, ayer), auth).fecha()).isEqualTo(ayer);
        assertThat(servicio.registrar(new RegistrarComidaRequest("Cena", true, true, aguacate), auth).fecha())
                .isEqualTo(ni.edu.uam.GimnasioAPI.util.FechaNegocio.hoy());
        assertThatThrownBy(() -> servicio.registrar(new RegistrarComidaRequest("Cena", true, true, aguacate, ayer.plusDays(2)), auth))
                .hasMessageContaining("no ha llegado");
        assertThatThrownBy(() -> servicio.registrar(new RegistrarComidaRequest("Cena", true, true, aguacate, ayer.minusDays(40)), auth))
                .hasMessageContaining("últimos 30 días");
    }

    @Test
    void elCalendarioDaUnDiaPorFechaConSusCalorias() {
        ObjetivoFisico objetivo = new ObjetivoFisico();
        objetivo.setCaloriasObjetivoKcal(2000);
        when(objetivos.findFirstBySocioIdOrderByFechaDesc(SOCIO_ID)).thenReturn(Optional.of(objetivo));
        java.time.LocalDate lunes = java.time.LocalDate.of(2026, 12, 14);
        ComidaRegistrada a = comida("Desayuno", 500); a.setFecha(lunes);
        ComidaRegistrada b = comida("Cena", 1500); b.setFecha(lunes);
        ComidaRegistrada c = comida("Almuerzo", 900); c.setFecha(lunes.plusDays(2));
        when(comidas.findBySocioIdAndFechaBetween(SOCIO_ID, lunes, lunes.plusDays(6))).thenReturn(List.of(a, b, c));

        var dias = servicio.dias(lunes, lunes.plusDays(6), auth);
        assertThat(dias).hasSize(7);
        assertThat(dias.get(0).caloriasKcal()).isEqualTo(2000);
        assertThat(dias.get(0).comidas()).isEqualTo(2);
        assertThat(dias.get(0).porcentaje()).isEqualTo(100);
        assertThat(dias.get(1).comidas()).isZero();
        assertThat(dias.get(2).porcentaje()).isEqualTo(45);
        assertThatThrownBy(() -> servicio.dias(lunes, lunes.plusDays(100), auth)).hasMessageContaining("62");
    }

    @Test
    void sinExcesoNoHayGrasaExcedente() {
        var b = ComidaService.balance(2000, 1200);
        assertThat(b.porcentaje()).isEqualTo(60);
        assertThat(b.excedente()).isZero();
        assertThat(ComidaService.balance(null, 500).porcentaje()).isNull();
    }

    @Test
    void elCupoDiarioSeRespetaYSeDevuelveSiLaIaFalla() {
        ReflectionTestUtils.setField(servicio, "limiteDia", 1);
        when(analizador.analizar(anyString(), anyString(), any())).thenThrow(new ServicioIaNoDisponibleException("caída"));
        assertThatThrownBy(() -> servicio.analizar(new AnalizarComidaRequest(FOTO), auth)).isInstanceOf(ServicioIaNoDisponibleException.class);
        assertThat(cupo.restantes(SOCIO_ID, CupoDiarioIa.Tipo.COMIDA, 1)).isEqualTo(1);

        reset(analizador);
        when(analizador.estaConfigurado()).thenReturn(true);
        iaResponde(RESPUESTA_GUACAMOLE);
        servicio.analizar(new AnalizarComidaRequest(FOTO), auth);
        assertThatThrownBy(() -> servicio.analizar(new AnalizarComidaRequest(FOTO), auth)).isInstanceOf(LimiteDiarioIaException.class);
    }

    @Test
    void unaFotoSinComidaSeRechazaSinGastarCupo() {
        iaResponde("{\"esComida\": false, \"ingredientes\": []}");
        assertThatThrownBy(() -> servicio.analizar(new AnalizarComidaRequest(FOTO), auth)).hasMessageContaining("No se reconoció comida");
        assertThat(cupo.restantes(SOCIO_ID, CupoDiarioIa.Tipo.COMIDA, 15)).isEqualTo(15);
    }

    @Test
    void sinIaNoHayAnalisisPorFoto() {
        when(analizador.estaConfigurado()).thenReturn(false);
        assertThatThrownBy(() -> servicio.analizar(new AnalizarComidaRequest(FOTO), auth)).isInstanceOf(ServicioIaNoDisponibleException.class);
    }

    private static ComidaRegistrada comida(String nombre, int kcal) {
        ComidaRegistrada c = new ComidaRegistrada();
        c.setId(UUID.randomUUID());
        c.setNombre(nombre);
        c.setCaloriasKcal(kcal);
        c.setProteinaG(10.0);
        c.setCarbohidratosG(10.0);
        c.setGrasasG(10.0);
        return c;
    }

    private void objetivoGuardado(double imc, int meta) {
        ni.edu.uam.GimnasioAPI.models.ObjetivoFisico o = new ni.edu.uam.GimnasioAPI.models.ObjetivoFisico();
        o.setObjetivo("BAJAR_PESO");
        o.setImc(imc);
        o.setGastoDiarioKcal(1940); o.setCaloriasObjetivoKcal(meta); o.setProteinaG(100); o.setCarbohidratosG(180); o.setGrasasG(46);
        when(objetivos.findFirstBySocioIdOrderByFechaDesc(SOCIO_ID)).thenReturn(Optional.of(o));
    }

    @Test
    void conImcMenorDe16ElDiarioNoMuestraMetas() {
        objetivoGuardado(14.7, 1940);
        var dia = servicio.resumen(null, auth);
        assertThat(dia.metaKcal()).isNull();
        assertThat(dia.metaProteinaG()).isNull();
        assertThat(dia.metaCarbohidratosG()).isNull();
        assertThat(dia.metaGrasasG()).isNull();
    }

    @Test
    void conBajoPesoElDiarioUsaElMantenimientoYNoElDeficitGuardado() {
        objetivoGuardado(17.0, 1650);
        var dia = servicio.resumen(null, auth);
        assertThat(dia.metaKcal()).isEqualTo(1940);
        assertThat(dia.metaGrasasG()).isEqualTo(54);
    }
}
