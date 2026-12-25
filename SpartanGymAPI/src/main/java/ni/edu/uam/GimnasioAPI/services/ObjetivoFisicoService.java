package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.AnalisisFoto;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.EstadoObjetivoResponse;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.ObjetivoFisicoRequest;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.ObjetivoFisicoResponse;
import ni.edu.uam.GimnasioAPI.dto.ObjetivoFisicoDtos.ObjetivoSocioEntrenadorResponse;
import ni.edu.uam.GimnasioAPI.exceptions.PesoMuyBajoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.exceptions.ServicioIaNoDisponibleException;
import ni.edu.uam.GimnasioAPI.ia.AnalizadorVision;
import ni.edu.uam.GimnasioAPI.ia.CupoDiarioIa;
import ni.edu.uam.GimnasioAPI.ia.ImagenAnalisis;
import ni.edu.uam.GimnasioAPI.ia.LecturaIa;
import ni.edu.uam.GimnasioAPI.models.ControlBiometrico;
import ni.edu.uam.GimnasioAPI.models.ObjetivoFisico;
import ni.edu.uam.GimnasioAPI.models.Rutina;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.repositories.ControlBiometricoRepository;
import ni.edu.uam.GimnasioAPI.repositories.ObjetivoFisicoRepository;
import ni.edu.uam.GimnasioAPI.repositories.RutinaRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Actividad;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Entrada;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Metas;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Objetivo;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Resultado;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Sexo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Objetivo físico del socio: datos iniciales → objetivo → foto. Los números salen de
 * {@link MetricasCorporales}; la IA solo estima la grasa a la vista y describe lo útil para
 * entrenar. La foto no se guarda. El entrenador ve los datos y arma la rutina.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ObjetivoFisicoService {

    static final String DESCARGO = "Estimación orientativa: no reemplaza a un médico ni a un nutricionista.";

    static final String INSTRUCCIONES = """
            Eres el asistente de un entrenador personal en un gimnasio. Respondes en español neutro.
            Recibes los datos de un socio, su objetivo y una foto de cuerpo entero.

            Tareas:
            1. Estima a la vista el porcentaje de grasa corporal (un número, por ejemplo 18).
            2. Describe solo lo útil para que el entrenador arme la rutina según el objetivo: postura,
               proporción entre tren superior e inferior y zonas a priorizar.

            Reglas:
            - No identifiques a la persona ni opines sobre su atractivo. Lenguaje respetuoso, de salud y rendimiento.
            - No hagas diagnósticos médicos.
            - Si la foto no muestra a una persona, no se ve el cuerpo o la persona no lleva ropa, pon
              "esPersona": false, "grasaEstimadaPct": null y explica en "observaciones" cómo tomarla bien.
            - "observaciones": una frase de 25 palabras como máximo.
            - "zonasPrioritarias": hasta 4, de 6 palabras como máximo cada una (ejemplo: "Espalda alta y hombros").

            Responde SOLO con un objeto JSON con estas claves exactas:
            {"esPersona": boolean, "grasaEstimadaPct": number | null, "observaciones": string,
             "zonasPrioritarias": [string]}
            """;

    private final AnalizadorVision analizador;
    private final CupoDiarioIa cupo;
    private final SocioDeSesion socioDeSesion;
    private final ObjetivoFisicoRepository objetivoRepository;
    private final ControlBiometricoRepository controlBiometricoRepository;
    private final RutinaRepository rutinaRepository;
    private final ObjectMapper json;
    private final FuncionesPlan funcionesPlan;

    @Value("${app.ia.limite-evaluaciones-dia:5}")
    private int limiteDia = 5;

    // ─── Socio ─────────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public EstadoObjetivoResponse estado(Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        Optional<ObjetivoFisico> ultimo = objetivoRepository.findFirstBySocioIdOrderByFechaDesc(socio.getUsuarioId());
        // La app instalada pinta un 0 donde falta la meta: mejor no mandarle el registro.
        boolean sinMetas = ultimo.map(o -> o.metas() == null).orElse(false);
        boolean fotoIncluida = funcionesPlan.fotoFisico(socio.getUsuarioId());
        return new EstadoObjetivoResponse(
                // Sin la función en el plan la app anterior se salta el paso de la foto.
                analizador.estaConfigurado() && fotoIncluida,
                sinMetas ? null : ultimo.map(this::aRespuesta).orElse(null),
                ultimo.map(o -> rutinaDespuesDe(socio.getUsuarioId(), o).isPresent()).orElse(false),
                sinMetas ? MetricasCorporales.VE_A_UN_PROFESIONAL : null,
                fotoIncluida);
    }

    @Transactional(readOnly = true)
    public List<ObjetivoFisicoResponse> historial(Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        return objetivoRepository.findTop20BySocioIdOrderByFechaDesc(socio.getUsuarioId()).stream()
                .map(this::aRespuesta).toList();
    }

    @Transactional(noRollbackFor = PesoMuyBajoException.class)
    public ObjetivoFisicoResponse registrar(ObjetivoFisicoRequest request, Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        if (request == null) {
            throw new ReglaNegocioException("Faltan tus datos.");
        }
        Entrada sinFoto = new Entrada(
                requerido(request.alturaCm(), "la altura"),
                requerido(request.pesoKg(), "el peso"),
                request.edad() == null ? -1 : request.edad(),
                enumerado(Sexo.class, request.sexo(), "el sexo"),
                enumerado(Actividad.class, request.actividad() == null ? "MODERADA" : request.actividad(), "tu nivel de actividad"),
                enumerado(Objetivo.class, request.objetivo(), "tu objetivo"),
                request.brazoCm(), request.cinturaCm(), null);
        if (request.foto() != null && !request.foto().isBlank()) funcionesPlan.exigirFotoFisico(socio.getUsuarioId());
        // Se valida antes de gastar un análisis de IA en datos que igual se rechazarían.
        boolean sinMetas = MetricasCorporales.calcular(sinFoto).imc() < MetricasCorporales.IMC_SIN_METAS;

        ImagenAnalisis foto = sinMetas || request.foto() == null || request.foto().isBlank()
                ? null : ImagenAnalisis.desdeDataUrl(request.foto());
        List<String> avisos = new ArrayList<>();
        AnalisisFoto analisis = null;
        Double grasaFoto = null;
        if (foto != null && analizador.estaConfigurado()) {
            cupo.consumir(socio.getUsuarioId(), CupoDiarioIa.Tipo.OBJETIVO, limiteDia);
            try {
                JsonNode ia = analizador.analizar(INSTRUCCIONES, pedido(sinFoto), foto);
                if (!ia.path("esPersona").asBoolean(true)) {
                    cupo.devolver(socio.getUsuarioId(), CupoDiarioIa.Tipo.OBJETIVO);
                    throw new ReglaNegocioException(LecturaIa.texto(ia, "observaciones", 300,
                            "No se ve tu cuerpo en la foto. Tómala de cuerpo entero, de frente, con ropa deportiva y buena luz."));
                }
                Double estimada = LecturaIa.numeroOpcional(ia, "grasaEstimadaPct");
                grasaFoto = estimada == null || estimada < 3 || estimada > 70 ? null : MetricasCorporales.redondear(estimada, 1);
                analisis = new AnalisisFoto(
                        LecturaIa.texto(ia, "observaciones", 400, ""),
                        LecturaIa.lista(ia, "zonasPrioritarias", 4, 80));
            } catch (ServicioIaNoDisponibleException e) {
                cupo.devolver(socio.getUsuarioId(), CupoDiarioIa.Tipo.OBJETIVO);
                avisos.add("La IA no respondió: se calculó con tus medidas.");
            }
        } else if (foto != null) {
            avisos.add("La foto no se analizó: la IA no está activa en tu gimnasio. Se calculó con tus medidas.");
        }

        Entrada entrada = new Entrada(sinFoto.alturaCm(), sinFoto.pesoKg(), sinFoto.edad(), sinFoto.sexo(),
                sinFoto.actividad(), sinFoto.objetivo(), sinFoto.brazoCm(), sinFoto.cinturaCm(), grasaFoto);
        Resultado r = MetricasCorporales.calcular(entrada);
        avisos.addAll(0, r.avisos());

        ObjetivoFisico o = new ObjetivoFisico();
        o.setSocioId(socio.getUsuarioId());
        o.setObjetivo(entrada.objetivo().name());
        o.setAlturaCm(entrada.alturaCm());
        o.setPesoKg(entrada.pesoKg());
        o.setEdad(entrada.edad());
        o.setSexo(entrada.sexo().name());
        o.setActividad(entrada.actividad().name());
        o.setBrazoCm(entrada.brazoCm());
        o.setCinturaCm(entrada.cinturaCm());
        o.setImc(r.imc());
        o.setCategoriaImc(r.categoriaImc());
        o.setIndiceCinturaAltura(r.indiceCinturaAltura());
        o.setGrasaCorporalPct(r.grasaCorporalPct());
        o.setMetodoGrasa(r.metodoGrasa().name());
        o.setGrasaFotoPct(grasaFoto);
        o.setCategoriaGrasa(r.categoriaGrasa());
        o.setMasaMagraKg(r.masaMagraKg());
        o.setMetabolismoBasalKcal(r.metabolismoBasalKcal());
        o.setGastoDiarioKcal(r.gastoDiarioKcal());
        o.setCaloriasObjetivoKcal(r.caloriasObjetivoKcal());
        o.setProteinaG(r.proteinaG());
        o.setCarbohidratosG(r.carbohidratosG());
        o.setGrasasG(r.grasasG());
        o.setConFoto(analisis != null);
        o.setAnalisisFoto(analisis == null && avisos.isEmpty() ? null : aJson(new Guardado(analisis, avisos)));
        o = objetivoRepository.save(o);

        // El peso también queda en "Progreso": el inicio muestra el peso reciente.
        ControlBiometrico control = new ControlBiometrico();
        control.setSocio(socio);
        control.setPesoKg(entrada.pesoKg());
        control.setMedidasNotas("Objetivo físico · " + nombreObjetivo(o.getObjetivo())
                + (entrada.cinturaCm() != null ? " · cintura " + entrada.cinturaCm() + " cm" : "")
                + (entrada.brazoCm() != null ? " · brazo " + entrada.brazoCm() + " cm" : ""));
        controlBiometricoRepository.save(control);

        log.info("Objetivo físico del socio {}: {} ({})", socio.getUsuarioId(), o.getObjetivo(),
                analisis != null ? "con foto analizada" : "solo medidas");
        if (sinMetas) throw new PesoMuyBajoException();
        return aRespuesta(o);
    }

    // ─── Entrenador ────────────────────────────────────────────────────────

    /** El acceso por sucursal lo revisa el controlador (@alcanceSucursal). */
    @Transactional(readOnly = true)
    public ObjetivoSocioEntrenadorResponse paraEntrenador(UUID socioId) {
        Optional<ObjetivoFisico> ultimo = objetivoRepository.findFirstBySocioIdOrderByFechaDesc(socioId);
        List<Rutina> rutinas = rutinaRepository.findBySocioUsuarioIdOrderByFechaAsignacionDesc(socioId);
        LocalDateTime ultimaRutina = rutinas.isEmpty() ? null : rutinas.get(0).getFechaAsignacion();
        boolean asignada = ultimo.map(o -> rutinaDespuesDe(rutinas, o).isPresent()).orElse(false);
        return new ObjetivoSocioEntrenadorResponse(socioId, ultimo.map(this::aRespuesta).orElse(null), asignada,
                FechaNegocio.enElGimnasio(ultimaRutina));
    }

    private Optional<Rutina> rutinaDespuesDe(UUID socioId, ObjetivoFisico o) {
        return rutinaDespuesDe(rutinaRepository.findBySocioUsuarioIdOrderByFechaAsignacionDesc(socioId), o);
    }

    /**
     * La rutina guarda la hora del servidor y el objetivo la del gimnasio: se comparan en la
     * misma zona, si no en Render (UTC) una rutina vieja parecería posterior.
     */
    private static Optional<Rutina> rutinaDespuesDe(List<Rutina> rutinas, ObjetivoFisico o) {
        LocalDateTime desde = o.getFecha().atZone(FechaNegocio.zona()).withZoneSameInstant(ZoneId.systemDefault()).toLocalDateTime();
        return rutinas.stream()
                .filter(r -> r.getFechaAsignacion() != null && !r.getFechaAsignacion().isBefore(desde))
                .findFirst();
    }

    // ─── Apoyo ─────────────────────────────────────────────────────────────

    static String pedido(Entrada e) {
        StringBuilder s = new StringBuilder("Datos del socio:\n")
                .append("- Sexo: ").append(e.sexo() == Sexo.MASCULINO ? "masculino" : "femenino")
                .append(", edad: ").append(e.edad()).append(" años\n")
                .append("- Altura: ").append(e.alturaCm()).append(" cm, peso: ").append(e.pesoKg()).append(" kg\n");
        if (e.brazoCm() != null) s.append("- Brazo: ").append(e.brazoCm()).append(" cm\n");
        if (e.cinturaCm() != null) s.append("- Cintura: ").append(e.cinturaCm()).append(" cm\n");
        s.append("- Objetivo: ").append(nombreObjetivo(e.objetivo().name())).append('\n')
                .append("Se adjunta la foto de cuerpo entero.");
        return s.toString();
    }

    /** Lo que se guarda en analisis_foto. */
    record Guardado(AnalisisFoto analisis, List<String> avisos) {
    }

    private ObjetivoFisicoResponse aRespuesta(ObjetivoFisico o) {
        Guardado guardado = leer(o.getAnalisisFoto());
        // Rangos y riesgo salen de lo guardado, sin volver a validar: un registro anterior a
        // una regla nueva (por ejemplo, el límite de IMC) se sigue pudiendo leer.
        double alturaM = o.getAlturaCm() / 100.0;
        Double ict = o.getIndiceCinturaAltura() != null ? o.getIndiceCinturaAltura()
                : o.getCinturaCm() == null ? null : MetricasCorporales.redondear(o.getCinturaCm() / o.getAlturaCm(), 2);
        String riesgo = ict == null ? null : ict < 0.5 ? "Saludable" : ict < 0.6 ? "Riesgo aumentado" : "Riesgo alto";
        Metas metas = o.metas();
        List<String> avisos = new ArrayList<>(guardado.avisos());
        if (metas != null && !metas.caloriasKcal().equals(o.getCaloriasObjetivoKcal())
                && !avisos.contains(MetricasCorporales.AVISO_BAJO_PESO)) {
            avisos.add(0, MetricasCorporales.AVISO_BAJO_PESO);
        }
        return new ObjetivoFisicoResponse(
                o.getId(), o.getFecha(), o.getObjetivo(), o.getAlturaCm(), o.getPesoKg(), o.getEdad(), o.getSexo(),
                o.getActividad(), o.getBrazoCm(), o.getCinturaCm(), o.getImc(), o.getCategoriaImc(),
                MetricasCorporales.redondear(18.5 * alturaM * alturaM, 1), MetricasCorporales.redondear(24.9 * alturaM * alturaM, 1),
                ict, riesgo,
                o.getGrasaCorporalPct(), o.getMetodoGrasa(), o.getGrasaFotoPct(), o.getCategoriaGrasa(), o.getMasaMagraKg(),
                o.getMetabolismoBasalKcal(), o.getGastoDiarioKcal(),
                metas == null ? null : metas.caloriasKcal(), metas == null ? null : metas.proteinaG(),
                metas == null ? null : metas.carbohidratosG(), metas == null ? null : metas.grasasG(),
                Boolean.TRUE.equals(o.getConFoto()), guardado.analisis(), avisos, DESCARGO);
    }

    private String aJson(Guardado guardado) {
        try {
            return json.writeValueAsString(guardado);
        } catch (JacksonException e) {
            throw new IllegalStateException("No se pudo guardar el análisis.", e);
        }
    }

    private Guardado leer(String texto) {
        if (texto == null || texto.isBlank()) return new Guardado(null, List.of());
        try {
            Guardado g = json.readValue(texto, Guardado.class);
            return new Guardado(g.analisis(), g.avisos() == null ? List.of() : g.avisos());
        } catch (JacksonException e) {
            log.warn("Análisis de foto guardado ilegible: {}", e.getOriginalMessage());
            return new Guardado(null, List.of());
        }
    }

    private static double requerido(Double valor, String campo) {
        if (valor == null) {
            throw new ReglaNegocioException("Falta " + campo + ".");
        }
        return valor;
    }

    private static <E extends Enum<E>> E enumerado(Class<E> tipo, String valor, String campo) {
        if (valor == null || valor.isBlank()) {
            throw new ReglaNegocioException("Indica " + campo + ".");
        }
        try {
            return Enum.valueOf(tipo, valor.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ReglaNegocioException("El valor de " + campo + " no es válido.");
        }
    }

    public static String nombreObjetivo(String objetivo) {
        return switch (objetivo == null ? "" : objetivo) {
            case "BAJAR_PESO" -> "bajar de peso";
            case "GANAR_MUSCULO" -> "ganar músculo";
            case "CUERPO_ATLETICO" -> "cuerpo atlético";
            default -> "sin objetivo";
        };
    }
}
