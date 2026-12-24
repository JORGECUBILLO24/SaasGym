package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Medidas corporales con fórmulas de referencia internacional. Todo es cálculo determinista:
 * la IA nunca inventa estos números; la foto solo aporta una estimación visual de la grasa.
 *
 * <ul>
 *   <li>IMC y sus categorías: Organización Mundial de la Salud (OMS), solo para adultos.</li>
 *   <li>Índice cintura/altura: riesgo cardiometabólico desde 0,5 (NICE, Reino Unido, 2022).</li>
 *   <li>Grasa con cintura: Relative Fat Mass (RFM, Woolcott y Bergman, 2018), validada con DXA.</li>
 *   <li>Grasa sin cintura: ecuación de Deurenberg (1991 adultos, 1991 adolescentes) a partir del IMC.</li>
 *   <li>Categorías de grasa: American Council on Exercise (ACE).</li>
 *   <li>Metabolismo basal: Mifflin-St Jeor (1990); gasto diario con los factores FAO/OMS/UNU.</li>
 *   <li>Proteína: 1,6 a 2,2 g por kg al día para quien entrena (ISSN, 2017).</li>
 * </ul>
 */
public final class MetricasCorporales {

    /** Bajo este IMC no hay déficit: la meta para bajar de peso se vuelve de mantenimiento. */
    private static final double IMC_BAJO_PESO = 18.5;

    /** Bajo este IMC no se muestra ninguna meta. */
    public static final double IMC_SIN_METAS = 16;

    public static final String VE_A_UN_PROFESIONAL = "Con un IMC menor de 16 no calculamos calorías ni macros: "
            + "habla con un médico o nutricionista antes de cambiar tu alimentación o tu entrenamiento.";

    public static final String AVISO_BAJO_PESO = "Tu peso está por debajo de lo saludable, así que no calculamos "
            + "una meta para bajar de peso: estas calorías son para mantenerlo.";

    /** Lo que se puede mostrar al socio y usar en Comidas. */
    public record Metas(Integer caloriasKcal, Integer proteinaG, Integer carbohidratosG, Integer grasasG) {
    }

    private MetricasCorporales() {
    }

    /**
     * Las metas guardadas, pasadas por la regla del bajo peso (también las calculadas antes de que
     * existiera): null bajo 16, y bajo 18,5 nunca menos que el gasto diario.
     */
    public static Metas metas(double imc, int gastoDiarioKcal, Metas guardadas) {
        if (imc < IMC_SIN_METAS) return null;
        if (imc < IMC_BAJO_PESO && guardadas.caloriasKcal() < gastoDiarioKcal) {
            return repartir(gastoDiarioKcal, guardadas.proteinaG());
        }
        return guardadas;
    }

    /** Un cuarto de las calorías en grasa, la proteína que toca y el resto en carbohidratos. */
    private static Metas repartir(double kcal, int proteinaG) {
        int grasas = (int) Math.round(kcal * 0.25 / 9);
        int carbohidratos = (int) Math.max(0, Math.round((kcal - proteinaG * 4 - grasas * 9) / 4));
        return new Metas((int) Math.round(kcal), proteinaG, carbohidratos, grasas);
    }

    public enum Sexo { MASCULINO, FEMENINO }

    /** Factor de actividad física sobre el metabolismo basal. */
    public enum Actividad {
        SEDENTARIA(1.2), LIGERA(1.375), MODERADA(1.55), INTENSA(1.725), MUY_INTENSA(1.9);

        private final double factor;

        Actividad(double factor) {
            this.factor = factor;
        }

        public double factor() {
            return factor;
        }
    }

    /** Lo que el socio elige antes de la foto. */
    public enum Objetivo { BAJAR_PESO, GANAR_MUSCULO, CUERPO_ATLETICO }

    /** De dónde sale la grasa corporal mostrada. */
    public enum MetodoGrasa { RFM, FOTO, IMC }

    /**
     * @param grasaFotoPct estimación visual de la IA a partir de la foto; null si no hubo
     */
    public record Entrada(
            double alturaCm, double pesoKg, int edad, Sexo sexo, Actividad actividad, Objetivo objetivo,
            Double brazoCm, Double cinturaCm, Double grasaFotoPct
    ) {
    }

    public record Resultado(
            double imc,
            String categoriaImc,
            double pesoSaludableMinKg,
            double pesoSaludableMaxKg,
            Double indiceCinturaAltura,
            String riesgoCintura,
            double grasaCorporalPct,
            MetodoGrasa metodoGrasa,
            String categoriaGrasa,
            double masaMagraKg,
            int metabolismoBasalKcal,
            int gastoDiarioKcal,
            int caloriasObjetivoKcal,
            int proteinaG,
            int carbohidratosG,
            int grasasG,
            boolean menorDeEdad,
            List<String> avisos
    ) {
    }

    public static Resultado calcular(Entrada e) {
        validar(e);
        double alturaM = e.alturaCm() / 100.0;
        double imc = redondear(e.pesoKg() / (alturaM * alturaM), 1);
        boolean menor = e.edad() < 18;
        List<String> avisos = new ArrayList<>();

        String categoriaImc = menor ? "No aplica en menores de 18 (la OMS usa percentiles)" : categoriaImc(imc);
        if (menor) {
            avisos.add("Eres menor de 18 años: no se calcula un déficit de calorías.");
        }

        Double ict = null;
        String riesgo = null;
        if (e.cinturaCm() != null) {
            ict = redondear(e.cinturaCm() / e.alturaCm(), 2);
            riesgo = ict < 0.5 ? "Saludable" : ict < 0.6 ? "Riesgo aumentado" : "Riesgo alto";
        }

        // Prioridad: la cintura (fórmula validada) por encima de la foto (estimación visual),
        // y la foto por encima del IMC (que no distingue músculo de grasa).
        double grasa;
        MetodoGrasa metodo;
        Double rfm = e.cinturaCm() == null ? null : grasaRfm(e.alturaCm(), e.cinturaCm(), e.sexo());
        if (rfm != null) {
            grasa = rfm;
            metodo = MetodoGrasa.RFM;
        } else if (e.grasaFotoPct() != null) {
            grasa = redondear(e.grasaFotoPct(), 1);
            metodo = MetodoGrasa.FOTO;
        } else {
            grasa = grasaDeurenberg(imc, e.edad(), e.sexo());
            metodo = MetodoGrasa.IMC;
            avisos.add("Grasa estimada con tu IMC: mide tu cintura para un cálculo más preciso.");
        }
        double masaMagra = redondear(e.pesoKg() * (1 - grasa / 100.0), 1);

        double tmb = 10 * e.pesoKg() + 6.25 * e.alturaCm() - 5 * e.edad() + (e.sexo() == Sexo.MASCULINO ? 5 : -161);
        double gasto = tmb * e.actividad().factor();
        double minimo = Math.max(tmb, e.sexo() == Sexo.MASCULINO ? 1500 : 1200);
        boolean bajoPeso = imc < IMC_BAJO_PESO;
        boolean sinDeficit = menor || bajoPeso;
        if (!menor && bajoPeso && e.objetivo() != Objetivo.GANAR_MUSCULO) {
            avisos.add(AVISO_BAJO_PESO);
        }
        double objetivoKcal = switch (e.objetivo()) {
            // Déficit moderado (15 %): nunca por debajo del metabolismo basal ni del mínimo prudente.
            case BAJAR_PESO -> sinDeficit ? gasto : Math.max(gasto * 0.85, minimo);
            // Superávit pequeño (10 %): más músculo con la menor grasa posible.
            case GANAR_MUSCULO -> gasto * 1.10;
            // Recomposición: déficit leve (5 %) con proteína alta.
            case CUERPO_ATLETICO -> sinDeficit ? gasto : Math.max(gasto * 0.95, minimo);
        };

        // Con IMC de 30 o más la proteína se calcula sobre el peso de un IMC 25.
        double pesoReferencia = imc >= 30 && !menor ? 25 * alturaM * alturaM : e.pesoKg();
        double proteinaPorKg = switch (e.objetivo()) {
            case BAJAR_PESO -> 2.0;
            case GANAR_MUSCULO -> 1.8;
            case CUERPO_ATLETICO -> 2.0;
        };
        int proteina = (int) Math.round(pesoReferencia * proteinaPorKg);
        Metas metas = repartir(objetivoKcal, proteina);

        return new Resultado(
                imc, categoriaImc,
                redondear(18.5 * alturaM * alturaM, 1), redondear(24.9 * alturaM * alturaM, 1),
                ict, riesgo,
                grasa, metodo, categoriaGrasa(grasa, e.sexo()), masaMagra,
                (int) Math.round(tmb), (int) Math.round(gasto), metas.caloriasKcal(),
                proteina, metas.carbohidratosG(), metas.grasasG(),
                menor, List.copyOf(avisos));
    }

    static String categoriaImc(double imc) {
        if (imc < 18.5) return "Bajo peso";
        if (imc < 25) return "Peso normal";
        if (imc < 30) return "Sobrepeso";
        if (imc < 35) return "Obesidad grado I";
        if (imc < 40) return "Obesidad grado II";
        return "Obesidad grado III";
    }

    /** RFM: hombres 64 − 20 × altura/cintura; mujeres 76 − 20 × altura/cintura. */
    static Double grasaRfm(double alturaCm, double cinturaCm, Sexo sexo) {
        double valor = (sexo == Sexo.MASCULINO ? 64 : 76) - 20 * (alturaCm / cinturaCm);
        if (Double.isNaN(valor) || valor < 3 || valor > 70) return null;
        return redondear(valor, 1);
    }

    /** Deurenberg: adultos 1,2·IMC + 0,23·edad − 10,8·sexo − 5,4; adolescentes 1,51·IMC − 0,70·edad − 3,6·sexo + 1,4. */
    static double grasaDeurenberg(double imc, int edad, Sexo sexo) {
        int s = sexo == Sexo.MASCULINO ? 1 : 0;
        double valor = edad < 18
                ? 1.51 * imc - 0.70 * edad - 3.6 * s + 1.4
                : 1.2 * imc + 0.23 * edad - 10.8 * s - 5.4;
        return redondear(Math.min(70, Math.max(3, valor)), 1);
    }

    /** Rangos del American Council on Exercise. */
    static String categoriaGrasa(double pct, Sexo sexo) {
        double[] limites = sexo == Sexo.MASCULINO ? new double[]{6, 14, 18, 25} : new double[]{14, 21, 25, 32};
        if (pct < limites[0]) return "Grasa esencial";
        if (pct < limites[1]) return "Atlético";
        if (pct < limites[2]) return "En forma";
        if (pct < limites[3]) return "Promedio";
        return "Elevado";
    }

    private static void validar(Entrada e) {
        if (e.sexo() == null || e.actividad() == null || e.objetivo() == null) {
            throw new ReglaNegocioException("Indica tu sexo, tu nivel de actividad y tu objetivo.");
        }
        rango(e.alturaCm(), 120, 230, "La altura debe estar entre 120 y 230 cm.");
        rango(e.pesoKg(), 30, 300, "El peso debe estar entre 30 y 300 kg.");
        rango(e.edad(), 14, 100, "La edad debe estar entre 14 y 100 años.");
        // Cada valor puede estar en rango y la combinación ser imposible (233 kg con 165 cm):
        // casi siempre es un error al escribir.
        double imc = e.pesoKg() / Math.pow(e.alturaCm() / 100.0, 2);
        if (imc < 12 || imc > 70) {
            throw new ReglaNegocioException("Revisa tu peso y tu altura: con esos datos el IMC sería "
                    + String.format(Locale.ROOT, "%.1f", imc) + ".");
        }
        if (e.brazoCm() != null) rango(e.brazoCm(), 15, 70, "El brazo debe estar entre 15 y 70 cm.");
        if (e.cinturaCm() != null) rango(e.cinturaCm(), 40, 200, "La cintura debe estar entre 40 y 200 cm.");
        if (e.grasaFotoPct() != null) rango(e.grasaFotoPct(), 3, 70, "Estimación de grasa fuera de rango.");
    }

    private static void rango(double valor, double min, double max, String mensaje) {
        if (Double.isNaN(valor) || valor < min || valor > max) {
            throw new ReglaNegocioException(mensaje);
        }
    }

    public static double redondear(double valor, int decimales) {
        return Double.parseDouble(String.format(Locale.ROOT, "%." + decimales + "f", valor));
    }
}
