package ni.edu.uam.GimnasioAPI.util;

import ni.edu.uam.GimnasioAPI.exceptions.ReglaNegocioException;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Actividad;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Entrada;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.MetodoGrasa;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Objetivo;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Resultado;
import ni.edu.uam.GimnasioAPI.util.MetricasCorporales.Sexo;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class MetricasCorporalesTest {

    private static Entrada hombre(Objetivo objetivo, Double cintura, Double grasaFoto) {
        return new Entrada(175, 80, 30, Sexo.MASCULINO, Actividad.MODERADA, objetivo, 35.0, cintura, grasaFoto);
    }

    @Test
    void imcYMetabolismoConFormulasDeReferencia() {
        Resultado r = MetricasCorporales.calcular(hombre(Objetivo.CUERPO_ATLETICO, null, null));
        assertThat(r.imc()).isEqualTo(26.1);
        assertThat(r.categoriaImc()).isEqualTo("Sobrepeso");
        // Mifflin-St Jeor: 10·80 + 6,25·175 − 5·30 + 5 = 1748,75
        assertThat(r.metabolismoBasalKcal()).isEqualTo(1749);
        assertThat(r.gastoDiarioKcal()).isEqualTo((int) Math.round(1748.75 * 1.55));
    }

    @Test
    void conCinturaLaGrasaSaleDeRfmAunqueHayaFoto() {
        Resultado r = MetricasCorporales.calcular(hombre(Objetivo.BAJAR_PESO, 90.0, 12.0));
        // RFM hombres: 64 − 20 · 175/90 = 25,1
        assertThat(r.grasaCorporalPct()).isCloseTo(25.1, within(0.05));
        assertThat(r.metodoGrasa()).isEqualTo(MetodoGrasa.RFM);
        assertThat(r.indiceCinturaAltura()).isEqualTo(0.51);
        assertThat(r.riesgoCintura()).isEqualTo("Riesgo aumentado");
        assertThat(r.masaMagraKg()).isCloseTo(80 * (1 - 0.251), within(0.1));
    }

    @Test
    void sinCinturaUsaLaFotoYSinFotoElImc() {
        assertThat(MetricasCorporales.calcular(hombre(Objetivo.GANAR_MUSCULO, null, 18.0)).metodoGrasa()).isEqualTo(MetodoGrasa.FOTO);
        Resultado r = MetricasCorporales.calcular(hombre(Objetivo.GANAR_MUSCULO, null, null));
        assertThat(r.metodoGrasa()).isEqualTo(MetodoGrasa.IMC);
        // Deurenberg: 1,2·26,1 + 0,23·30 − 10,8 − 5,4 = 22,0
        assertThat(r.grasaCorporalPct()).isCloseTo(22.0, within(0.1));
        assertThat(r.avisos()).anyMatch(a -> a.contains("cintura"));
    }

    @Test
    void laMetaDeCaloriasDependeDelObjetivo() {
        int gasto = MetricasCorporales.calcular(hombre(Objetivo.CUERPO_ATLETICO, null, null)).gastoDiarioKcal();
        assertThat(MetricasCorporales.calcular(hombre(Objetivo.BAJAR_PESO, null, null)).caloriasObjetivoKcal())
                .isCloseTo((int) Math.round(gasto * 0.85), within(2));
        assertThat(MetricasCorporales.calcular(hombre(Objetivo.GANAR_MUSCULO, null, null)).caloriasObjetivoKcal())
                .isCloseTo((int) Math.round(gasto * 1.10), within(2));
        assertThat(MetricasCorporales.calcular(hombre(Objetivo.CUERPO_ATLETICO, null, null)).caloriasObjetivoKcal())
                .isCloseTo((int) Math.round(gasto * 0.95), within(2));
    }

    @Test
    void bajarDePesoNuncaBajaDelMetabolismoBasal() {
        Resultado r = MetricasCorporales.calcular(new Entrada(150, 45, 60, Sexo.FEMENINO, Actividad.SEDENTARIA,
                Objetivo.BAJAR_PESO, null, null, null));
        assertThat(r.caloriasObjetivoKcal()).isGreaterThanOrEqualTo(Math.max(r.metabolismoBasalKcal(), 1200));
    }

    @Test
    void unMenorNoRecibeDeficit() {
        Resultado r = MetricasCorporales.calcular(new Entrada(165, 70, 16, Sexo.MASCULINO, Actividad.MODERADA,
                Objetivo.BAJAR_PESO, null, null, null));
        assertThat(r.caloriasObjetivoKcal()).isEqualTo(r.gastoDiarioKcal());
        assertThat(r.menorDeEdad()).isTrue();
    }

    @Test
    void rechazaMedidasImposibles() {
        assertThatThrownBy(() -> MetricasCorporales.calcular(new Entrada(300, 80, 30, Sexo.MASCULINO,
                Actividad.MODERADA, Objetivo.BAJAR_PESO, null, null, null))).isInstanceOf(ReglaNegocioException.class);
        assertThatThrownBy(() -> MetricasCorporales.calcular(new Entrada(175, 80, 30, Sexo.MASCULINO,
                Actividad.MODERADA, Objetivo.BAJAR_PESO, 5.0, null, null))).hasMessageContaining("brazo");
        // Cada dato en rango, pero juntos imposibles: IMC 85,6.
        assertThatThrownBy(() -> MetricasCorporales.calcular(new Entrada(165, 233, 27, Sexo.FEMENINO,
                Actividad.MODERADA, Objetivo.GANAR_MUSCULO, null, null, null))).hasMessageContaining("IMC sería 85.6");
    }

    private static Resultado bajarOAtletico(double alturaCm, double pesoKg, Objetivo objetivo) {
        return MetricasCorporales.calcular(new Entrada(alturaCm, pesoKg, 30, Sexo.FEMENINO, Actividad.MODERADA,
                objetivo, null, null, null));
    }

    @Test
    void conBajoPesoNoHayMetaParaBajarYSeExplicaPorQue() {
        for (Objetivo objetivo : new Objetivo[]{Objetivo.BAJAR_PESO, Objetivo.CUERPO_ATLETICO}) {
            Resultado r = bajarOAtletico(175, 52, objetivo);
            assertThat(r.imc()).isEqualTo(17.0);
            assertThat(r.caloriasObjetivoKcal()).isEqualTo(r.gastoDiarioKcal());
            assertThat(r.avisos()).anyMatch(a -> a.contains("no calculamos una meta para bajar de peso"));
        }
        // Subir sí se puede: el superávit se mantiene.
        Resultado subir = bajarOAtletico(175, 52, Objetivo.GANAR_MUSCULO);
        assertThat(subir.caloriasObjetivoKcal()).isGreaterThan(subir.gastoDiarioKcal());
    }

    @Test
    void conPesoNormalSigueHabiendoDeficit() {
        Resultado r = bajarOAtletico(175, 70, Objetivo.BAJAR_PESO);
        assertThat(r.caloriasObjetivoKcal()).isLessThan(r.gastoDiarioKcal());
        assertThat(r.avisos()).noneMatch(a -> a.contains("bajar de peso"));
    }

    @Test
    void conImcMayorDe40LaMetaYLosMacrosSeSiguenCalculando() {
        Resultado r = bajarOAtletico(170, 125, Objetivo.BAJAR_PESO);
        assertThat(r.imc()).isGreaterThan(40);
        assertThat(r.caloriasObjetivoKcal()).isPositive().isLessThan(r.gastoDiarioKcal());
        assertThat(r.proteinaG()).isPositive();
        assertThat(r.carbohidratosG()).isPositive();
        assertThat(r.grasasG()).isPositive();
    }
}
