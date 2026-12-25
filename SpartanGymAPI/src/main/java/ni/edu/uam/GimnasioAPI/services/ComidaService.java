package ni.edu.uam.GimnasioAPI.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.AnalizarComidaRequest;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.ComidaResponse;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.DiaComidasResponse;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.IngredientePropuesto;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.IngredienteRequest;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.IngredienteResponse;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.PropuestaComidaResponse;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.RegistrarComidaRequest;
import ni.edu.uam.GimnasioAPI.dto.ComidaDtos.ResumenDiaResponse;
import ni.edu.uam.GimnasioAPI.exceptions.RecursoNoEncontradoException;
import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.exceptions.ServicioIaNoDisponibleException;
import ni.edu.uam.GimnasioAPI.ia.AnalizadorVision;
import ni.edu.uam.GimnasioAPI.ia.CupoDiarioIa;
import ni.edu.uam.GimnasioAPI.ia.ImagenAnalisis;
import ni.edu.uam.GimnasioAPI.ia.LecturaIa;
import ni.edu.uam.GimnasioAPI.models.ComidaRegistrada;
import ni.edu.uam.GimnasioAPI.models.IngredienteComida;
import ni.edu.uam.GimnasioAPI.models.ObjetivoFisico;
import ni.edu.uam.GimnasioAPI.models.Socio;
import ni.edu.uam.GimnasioAPI.nutricion.BaseNutricional;
import ni.edu.uam.GimnasioAPI.nutricion.BaseNutricional.Nutrientes100g;
import ni.edu.uam.GimnasioAPI.repositories.ComidaRegistradaRepository;
import ni.edu.uam.GimnasioAPI.repositories.ObjetivoFisicoRepository;
import ni.edu.uam.GimnasioAPI.util.FechaNegocio;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Metas;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Comidas del socio, separadas del objetivo físico:
 * <ol>
 *   <li>Foto: la IA nombra el platillo y separa sus ingredientes (nada se guarda aún).</li>
 *   <li>El socio confirma: si lo pesó, en gramos; si no, cuánto echó (gramos o piezas).</li>
 *   <li>Las calorías salen de USDA FoodData Central por 100 g; la estimación de la IA solo
 *       se usa si el alimento no está en la base.</li>
 * </ol>
 * La meta del día es la del último objetivo físico.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ComidaService {

    static final String DESCARGO = "Calorías calculadas con USDA FoodData Central. Estimación orientativa: no reemplaza a un nutricionista.";
    /** Energía de 1 g de tejido adiposo (aprox. 7 700 kcal por kg). */
    static final double KCAL_POR_GRAMO_GRASA = 7.7;
    static final String FUENTE_USDA = "USDA";
    static final String FUENTE_ESTIMADO = "ESTIMADO";
    private static final Set<String> UNIDADES = Set.of("G", "UNIDAD");
    private static final Set<String> CONFIANZAS = Set.of("ALTA", "MEDIA", "BAJA");
    private static final int MAXIMO_INGREDIENTES = 15;
    static final int MAXIMO_DIAS_ATRAS = 30;
    static final int MAXIMO_DIAS_RANGO = 62;
    private static final Set<String> NOMBRES_GENERICOS = Set.of("comida", "plato", "platillo", "alimento", "comida casera");

    static final String INSTRUCCIONES = """
            Eres el asistente de nutrición de un gimnasio. Respondes en español neutro.
            Miras la foto de una comida y:
            1. Le pones un nombre concreto a lo que ves (ejemplos: "Guacamole con totopos", "Gallo pinto con huevo frito").
               Nunca un nombre genérico como "Comida" o "Plato".
            2. Separas sus ingredientes principales (máximo 8) para que el socio confirme cuánto usó.

            Por cada ingrediente:
            - "nombre": en español y corto ("Aguacate", "Huevo", "Tortilla de maíz").
            - "nombreIngles": término de búsqueda para USDA FoodData Central, genérico y con su
              preparación ("avocado raw", "egg whole fried", "tortillas corn", "rice white cooked").
            - "unidad": "UNIDAD" si se cuenta por piezas (huevos, tortillas, rebanadas de pan, frutas
              enteras); "G" si se mide por peso (aguacate machacado, arroz, carne, frijoles, salsas).
            - "cantidadEstimada": lo que se ve en la foto: gramos si la unidad es "G", piezas si es "UNIDAD".
            - "gramosPorUnidad": peso típico de una pieza (huevo 50, tortilla 30); 0 si la unidad es "G".
            - "pregunta": lo que se le pregunta al socio, corta ("¿Cuántos gramos de aguacate?", "¿Cuántos huevos?").
            - "kcal100g", "proteina100g", "carbohidratos100g", "grasas100g": valores de referencia por
              100 g de ese ingrediente (respaldo si la base no lo tiene).

            Si la foto no muestra comida, pon "esComida": false y "ingredientes": [].
            Responde SOLO con un objeto JSON con estas claves exactas:
            {"esComida": boolean, "platillo": string, "confianza": "ALTA" | "MEDIA" | "BAJA",
             "ingredientes": [{"nombre": string, "nombreIngles": string, "unidad": "G" | "UNIDAD",
               "cantidadEstimada": number, "gramosPorUnidad": number, "pregunta": string,
               "kcal100g": number, "proteina100g": number, "carbohidratos100g": number, "grasas100g": number}]}
            """;

    private final AnalizadorVision analizador;
    private final BaseNutricional baseNutricional;
    private final CupoDiarioIa cupo;
    private final SocioDeSesion socioDeSesion;
    private final ComidaRegistradaRepository comidaRepository;
    private final ObjetivoFisicoRepository objetivoRepository;
    private final FuncionesPlan funcionesPlan;

    @Value("${app.ia.limite-comidas-dia:15}")
    private int limiteDia = 15;

    // ─── 1. Foto → propuesta ───────────────────────────────────────────────

    public PropuestaComidaResponse analizar(AnalizarComidaRequest request, Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        funcionesPlan.exigirComidas(socio.getUsuarioId());
        if (!analizador.estaConfigurado()) {
            throw new ServicioIaNoDisponibleException(
                    "El análisis de comidas por foto necesita la IA, que no está activa en tu gimnasio.");
        }
        ImagenAnalisis foto = ImagenAnalisis.desdeDataUrl(request == null ? null : request.foto());
        cupo.consumir(socio.getUsuarioId(), CupoDiarioIa.Tipo.COMIDA, limiteDia);
        JsonNode ia;
        try {
            ia = analizador.analizar(INSTRUCCIONES, "Analiza esta comida.", foto);
        } catch (ServicioIaNoDisponibleException e) {
            cupo.devolver(socio.getUsuarioId(), CupoDiarioIa.Tipo.COMIDA);
            throw e;
        }
        List<IngredientePropuesto> ingredientes = new ArrayList<>();
        for (JsonNode nodo : ia.path("ingredientes")) {
            if (ingredientes.size() >= 10) break;
            IngredientePropuesto propuesto = propuesto(nodo);
            if (propuesto != null) ingredientes.add(propuesto);
        }
        if (!ia.path("esComida").asBoolean(true) || ingredientes.isEmpty()) {
            cupo.devolver(socio.getUsuarioId(), CupoDiarioIa.Tipo.COMIDA);
            throw new ReglaNegocioException("No se reconoció comida en la foto. Toma el plato completo, de cerca y con buena luz.");
        }
        String nombre = LecturaIa.texto(ia, "platillo", 120, "");
        if (nombre.isEmpty() || NOMBRES_GENERICOS.contains(nombre.toLowerCase(Locale.ROOT))) {
            // Siempre un nombre de lo que se analizó: si la IA no lo dio, sus ingredientes.
            nombre = nombreDesdeIngredientes(ingredientes);
        }
        log.info("Comida analizada para el socio {}: «{}», {} ingredientes", socio.getUsuarioId(), nombre, ingredientes.size());
        return new PropuestaComidaResponse(
                nombre,
                LecturaIa.opcion(ia, "confianza", CONFIANZAS, "MEDIA"),
                List.copyOf(ingredientes),
                cupo.restantes(socio.getUsuarioId(), CupoDiarioIa.Tipo.COMIDA, limiteDia));
    }

    private IngredientePropuesto propuesto(JsonNode nodo) {
        String nombre = LecturaIa.texto(nodo, "nombre", 120, "");
        if (nombre.isEmpty()) return null;
        String ingles = LecturaIa.texto(nodo, "nombreIngles", 120, "");
        String unidad = LecturaIa.opcion(nodo, "unidad", UNIDADES, "G");
        double gramosPorUnidad = unidad.equals("UNIDAD") ? LecturaIa.numero(nodo, "gramosPorUnidad", 1, 1000) : 0;
        if (unidad.equals("UNIDAD") && gramosPorUnidad <= 1) gramosPorUnidad = 50;
        double cantidad = unidad.equals("UNIDAD")
                ? Math.max(1, Math.round(LecturaIa.numero(nodo, "cantidadEstimada", 0, 50)))
                : Math.round(LecturaIa.numero(nodo, "cantidadEstimada", 0, 5000));
        String pregunta = LecturaIa.texto(nodo, "pregunta", 120,
                unidad.equals("UNIDAD") ? "¿Cuántas piezas de " + minuscula(nombre) + "?" : "¿Cuántos gramos de " + minuscula(nombre) + "?");

        Optional<Nutrientes100g> usda = baseNutricional.buscar(ingles.isEmpty() ? nombre : ingles);
        Nutrientes100g valores = usda.orElseGet(() -> new Nutrientes100g(
                LecturaIa.numero(nodo, "kcal100g", 0, 900),
                LecturaIa.numero(nodo, "proteina100g", 0, 100),
                LecturaIa.numero(nodo, "carbohidratos100g", 0, 100),
                LecturaIa.numero(nodo, "grasas100g", 0, 100),
                null));
        return new IngredientePropuesto(nombre, ingles, unidad, cantidad, gramosPorUnidad, pregunta,
                redondear(valores.kcal()), redondear(valores.proteinaG()), redondear(valores.carbohidratosG()),
                redondear(valores.grasasG()), usda.isPresent() ? FUENTE_USDA : FUENTE_ESTIMADO, valores.referencia());
    }

    // ─── 2. Cantidades confirmadas → registro ──────────────────────────────

    @Transactional
    public ComidaResponse registrar(RegistrarComidaRequest request, Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        funcionesPlan.exigirComidas(socio.getUsuarioId());
        if (request == null) throw new ReglaNegocioException("Faltan los datos de la comida.");
        String nombre = request.nombre() == null ? "" : request.nombre().strip();
        if (nombre.isEmpty()) throw new ReglaNegocioException("Ponle un nombre a la comida.");
        if (nombre.length() > 120) nombre = nombre.substring(0, 120).strip();
        List<IngredienteRequest> pedidos = request.ingredientes() == null ? List.of() : request.ingredientes();
        if (pedidos.isEmpty()) throw new ReglaNegocioException("Agrega al menos un ingrediente.");
        if (pedidos.size() > MAXIMO_INGREDIENTES) throw new ReglaNegocioException("Máximo " + MAXIMO_INGREDIENTES + " ingredientes por comida.");

        ComidaRegistrada comida = new ComidaRegistrada();
        comida.setSocioId(socio.getUsuarioId());
        comida.setNombre(nombre);
        comida.setPesada(Boolean.TRUE.equals(request.pesada()));
        comida.setConFoto(Boolean.TRUE.equals(request.conFoto()));
        // Se guarda en el día que el socio tiene elegido en el calendario (hoy si no eligió).
        comida.setFecha(diaValido(request.fecha()));
        double kcal = 0, proteina = 0, carbohidratos = 0, grasas = 0;
        int orden = 1;
        for (IngredienteRequest pedido : pedidos) {
            IngredienteComida ingrediente = calcular(pedido, orden++);
            comida.agregar(ingrediente);
            kcal += ingrediente.getCaloriasKcal();
            proteina += ingrediente.getProteinaG();
            carbohidratos += ingrediente.getCarbohidratosG();
            grasas += ingrediente.getGrasasG();
        }
        comida.setCaloriasKcal((int) Math.round(kcal));
        comida.setProteinaG(redondear(proteina));
        comida.setCarbohidratosG(redondear(carbohidratos));
        comida.setGrasasG(redondear(grasas));
        comida = comidaRepository.save(comida);
        log.info("Comida registrada por el socio {}: {} kcal", socio.getUsuarioId(), comida.getCaloriasKcal());
        Integer meta = metasDe(metaDe(socio.getUsuarioId())).map(Metas::caloriasKcal).orElse(null);
        return aRespuesta(comida, meta);
    }

    /** Gramos × valores por 100 g de USDA (o de la estimación, si USDA no lo tiene). */
    IngredienteComida calcular(IngredienteRequest p, int orden) {
        String nombre = p.nombre() == null ? "" : p.nombre().strip();
        if (nombre.isEmpty()) throw new ReglaNegocioException("Cada ingrediente necesita un nombre.");
        if (nombre.length() > 120) nombre = nombre.substring(0, 120).strip();
        String unidad = p.unidad() == null ? "G" : p.unidad().strip().toUpperCase(Locale.ROOT);
        if (!UNIDADES.contains(unidad)) throw new ReglaNegocioException("Unidad no válida para " + nombre + ".");
        double cantidad = p.cantidad() == null ? -1 : p.cantidad();
        double gramos;
        if (unidad.equals("G")) {
            if (cantidad <= 0 || cantidad > 5000) throw new ReglaNegocioException("Indica los gramos de " + minuscula(nombre) + " (entre 1 y 5000).");
            gramos = cantidad;
        } else {
            if (cantidad <= 0 || cantidad > 50) throw new ReglaNegocioException("Indica cuántas piezas de " + minuscula(nombre) + " (entre 1 y 50).");
            double porUnidad = p.gramosPorUnidad() == null ? 0 : p.gramosPorUnidad();
            if (porUnidad < 1 || porUnidad > 1000) throw new ReglaNegocioException("Falta el peso por pieza de " + minuscula(nombre) + ".");
            gramos = cantidad * porUnidad;
        }

        String termino = p.nombreIngles() == null || p.nombreIngles().isBlank() ? nombre : p.nombreIngles();
        Optional<Nutrientes100g> usda = baseNutricional.buscar(termino);
        Nutrientes100g valores;
        if (usda.isPresent()) {
            valores = usda.get();
        } else if (p.kcal100g() != null) {
            valores = new Nutrientes100g(acotar(p.kcal100g(), 900), acotar(p.proteina100g(), 100),
                    acotar(p.carbohidratos100g(), 100), acotar(p.grasas100g(), 100), null);
        } else {
            throw new ReglaNegocioException("No se encontró «" + nombre + "» en la base de alimentos.");
        }

        IngredienteComida i = new IngredienteComida();
        i.setOrden(orden);
        i.setNombre(nombre);
        i.setUnidad(unidad);
        i.setCantidad(redondear(cantidad));
        i.setGramos(redondear(gramos));
        i.setCaloriasKcal(redondear(gramos * valores.kcal() / 100));
        i.setProteinaG(redondear(gramos * valores.proteinaG() / 100));
        i.setCarbohidratosG(redondear(gramos * valores.carbohidratosG() / 100));
        i.setGrasasG(redondear(gramos * valores.grasasG() / 100));
        i.setFuente(usda.isPresent() ? FUENTE_USDA : FUENTE_ESTIMADO);
        i.setReferencia(valores.referencia());
        return i;
    }

    // ─── 3. Diario del día ─────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public ResumenDiaResponse resumen(LocalDate fecha, Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        LocalDate dia = fecha == null ? FechaNegocio.hoy() : fecha;
        Optional<ObjetivoFisico> objetivo = metaDe(socio.getUsuarioId());
        Optional<Metas> metas = metasDe(objetivo);
        Integer meta = metas.map(Metas::caloriasKcal).orElse(null);
        List<ComidaResponse> comidas = comidaRepository.findBySocioIdAndFechaOrderByCreadoEnAsc(socio.getUsuarioId(), dia)
                .stream().map(c -> aRespuesta(c, meta)).toList();
        int consumidas = comidas.stream().mapToInt(ComidaResponse::caloriasKcal).sum();
        Balance b = balance(meta, consumidas);
        boolean incluida = funcionesPlan.comidas(socio.getUsuarioId());
        return new ResumenDiaResponse(
                dia, meta, consumidas, b.restantes(), b.porcentaje(), b.excedente(), b.grasaExcedenteG(),
                objetivo.map(ObjetivoFisico::getObjetivo).orElse(null),
                metas.map(Metas::proteinaG).orElse(null),
                metas.map(Metas::carbohidratosG).orElse(null),
                metas.map(Metas::grasasG).orElse(null),
                redondear(comidas.stream().mapToDouble(ComidaResponse::proteinaG).sum()),
                redondear(comidas.stream().mapToDouble(ComidaResponse::carbohidratosG).sum()),
                redondear(comidas.stream().mapToDouble(ComidaResponse::grasasG).sum()),
                // Sin la función en el plan tampoco hay análisis: así la app anterior no ofrece un botón que falla.
                analizador.estaConfigurado() && incluida,
                cupo.restantes(socio.getUsuarioId(), CupoDiarioIa.Tipo.COMIDA, limiteDia),
                comidas, DESCARGO, incluida);
    }

    /** Calorías por día entre dos fechas (máximo 62 días), para la tira de días de la app. */
    @Transactional(readOnly = true)
    public List<DiaComidasResponse> dias(LocalDate desde, LocalDate hasta, Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        LocalDate fin = hasta == null ? FechaNegocio.hoy() : hasta;
        LocalDate inicio = desde == null ? fin.minusDays(6) : desde;
        if (inicio.isAfter(fin)) throw new ReglaNegocioException("La fecha inicial va después de la final.");
        if (inicio.plusDays(MAXIMO_DIAS_RANGO).isBefore(fin)) {
            throw new ReglaNegocioException("Consulta como máximo " + MAXIMO_DIAS_RANGO + " días a la vez.");
        }
        Integer meta = metasDe(metaDe(socio.getUsuarioId())).map(Metas::caloriasKcal).orElse(null);
        Map<LocalDate, int[]> porDia = new TreeMap<>();
        for (ComidaRegistrada c : comidaRepository.findBySocioIdAndFechaBetween(socio.getUsuarioId(), inicio, fin)) {
            int[] acumulado = porDia.computeIfAbsent(c.getFecha(), d -> new int[2]);
            acumulado[0] += c.getCaloriasKcal();
            acumulado[1]++;
        }
        List<DiaComidasResponse> salida = new ArrayList<>();
        for (LocalDate d = inicio; !d.isAfter(fin); d = d.plusDays(1)) {
            int[] a = porDia.getOrDefault(d, new int[2]);
            salida.add(new DiaComidasResponse(d, a[0], a[1], balance(meta, a[0]).porcentaje()));
        }
        return salida;
    }

    /** Hoy o un día pasado reciente: no se registran comidas del futuro. */
    static LocalDate diaValido(LocalDate fecha) {
        LocalDate hoy = FechaNegocio.hoy();
        if (fecha == null) return hoy;
        if (fecha.isAfter(hoy)) throw new ReglaNegocioException("No puedes registrar comidas de un día que no ha llegado.");
        if (fecha.isBefore(hoy.minusDays(MAXIMO_DIAS_ATRAS))) {
            throw new ReglaNegocioException("Solo puedes registrar comidas de los últimos " + MAXIMO_DIAS_ATRAS + " días.");
        }
        return fecha;
    }

    @Transactional
    public void eliminar(UUID id, Authentication auth) {
        Socio socio = socioDeSesion.obtener(auth);
        ComidaRegistrada comida = comidaRepository.findByIdAndSocioId(id, socio.getUsuarioId())
                .orElseThrow(() -> new RecursoNoEncontradoException("Esa comida no está en tu diario."));
        comidaRepository.delete(comida);
    }

    /** Cuánto falta o cuánto se pasó. Si se pasó: el excedente y su equivalente en grasa. */
    record Balance(Integer restantes, Integer porcentaje, int excedente, double grasaExcedenteG) {
    }

    static Balance balance(Integer meta, int consumidas) {
        if (meta == null || meta <= 0) return new Balance(null, null, 0, 0);
        int excedente = Math.max(0, consumidas - meta);
        return new Balance(meta - consumidas, (int) Math.round(consumidas * 100.0 / meta), excedente,
                Math.round(excedente / KCAL_POR_GRAMO_GRASA * 10) / 10.0);
    }

    // ─── Apoyo ─────────────────────────────────────────────────────────────

    private Optional<ObjetivoFisico> metaDe(UUID socioId) {
        return objetivoRepository.findFirstBySocioIdOrderByFechaDesc(socioId);
    }

    /** Vacío sin objetivo, o con un peso para el que no corresponde ninguna meta. */
    private static Optional<Metas> metasDe(Optional<ObjetivoFisico> objetivo) {
        return objetivo.map(ObjetivoFisico::metas);
    }

    private static ComidaResponse aRespuesta(ComidaRegistrada c, Integer meta) {
        List<IngredienteResponse> ingredientes = c.getIngredientes().stream()
                .map(i -> new IngredienteResponse(i.getNombre(), i.getCantidad(), i.getUnidad(), i.getGramos(),
                        i.getCaloriasKcal(), i.getProteinaG(), i.getCarbohidratosG(), i.getGrasasG(),
                        i.getFuente(), i.getReferencia()))
                .toList();
        Integer aporte = meta == null || meta <= 0 ? null : (int) Math.round(c.getCaloriasKcal() * 100.0 / meta);
        return new ComidaResponse(c.getId(), c.getFecha(), c.getCreadoEn(), c.getNombre(),
                Boolean.TRUE.equals(c.getPesada()), Boolean.TRUE.equals(c.getConFoto()), c.getCaloriasKcal(),
                c.getProteinaG(), c.getCarbohidratosG(), c.getGrasasG(), aporte, ingredientes);
    }

    static String nombreDesdeIngredientes(List<IngredientePropuesto> ingredientes) {
        List<String> crudos = ingredientes.stream().map(IngredientePropuesto::nombre).limit(3).toList();
        List<String> nombres = new ArrayList<>();
        for (int i = 0; i < crudos.size(); i++) nombres.add(i == 0 ? crudos.get(i) : minuscula(crudos.get(i)));
        String texto = nombres.size() == 1 ? nombres.get(0)
                : String.join(", ", nombres.subList(0, nombres.size() - 1)) + " y " + minuscula(nombres.get(nombres.size() - 1));
        return texto.length() > 120 ? texto.substring(0, 120).strip() : texto;
    }

    private static String minuscula(String texto) {
        return texto.isEmpty() ? texto : texto.substring(0, 1).toLowerCase(Locale.ROOT) + texto.substring(1);
    }

    private static double acotar(Double valor, double max) {
        if (valor == null || Double.isNaN(valor) || valor < 0) return 0;
        return Math.min(max, valor);
    }

    static double redondear(double valor) {
        return Math.round(valor * 10) / 10.0;
    }
}
