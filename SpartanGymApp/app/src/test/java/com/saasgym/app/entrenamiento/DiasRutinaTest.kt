package com.saasgym.app.entrenamiento

import com.saasgym.app.network.EjercicioRutinaResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Qué toca cada día: 1 es lunes y 7 es domingo, como lo manda la API. */
class DiasRutinaTest {
    private fun ejercicio(id: Long, dia: Int?) = EjercicioRutinaResponse(ejercicioId = id, diaSemana = dia)
    private fun List<EjercicioRutinaResponse>.ids() = map { it.ejercicioId }

    @Test
    fun elDiaDeLaSemanaEmpiezaEnLunes() {
        assertEquals(1, diaSemanaDe("2026-12-21"))
        assertEquals(2, diaSemanaDe("2026-12-22"))
        assertEquals(7, diaSemanaDe("2026-12-27"))
    }

    @Test
    fun hoySalenLosDeHoyYLosQueNoTienenDia() {
        val plan = listOf(ejercicio(1, 1), ejercicio(2, 2), ejercicio(3, null), ejercicio(4, 2), ejercicio(5, 9))
        assertEquals(listOf(2L, 3L, 4L, 5L), delDia(plan, 2) { it.dia }.ids())
        assertEquals(listOf(3L, 5L), delDia(plan, 6) { it.dia }.ids())
    }

    @Test
    fun siHoyNoHaySeSabeCualSigue() {
        val plan = listOf(ejercicio(1, 1), ejercicio(4, 4), ejercicio(5, 4))
        assertTrue(delDia(plan, 2) { it.dia }.isEmpty())
        val sigue = proximoDia(plan, 2) { it.dia }!!
        assertEquals(4, sigue.dia)
        assertEquals(listOf(4L, 5L), sigue.ejercicios.ids())
        // Después del último día de la semana sigue el primero de la próxima.
        assertEquals(1, proximoDia(plan, 5) { it.dia }!!.dia)
        // Con un solo día, el que sigue es el mismo de la otra semana.
        assertEquals(1, proximoDia(listOf(ejercicio(1, 1)), 1) { it.dia }!!.dia)
        assertNull(proximoDia(listOf(ejercicio(1, null)), 1) { it.dia })
    }

    @Test
    fun elPlanCompletoSeAgrupaPorDiaYLosSinDiaVanAlFinal() {
        val plan = listOf(ejercicio(3, null), ejercicio(4, 4), ejercicio(1, 1), ejercicio(5, 4))
        val grupos = porDia(plan) { it.dia }
        assertEquals(listOf(1, 4, null), grupos.map { it.first })
        assertEquals(listOf(4L, 5L), grupos[1].second.ids())
    }

    @Test
    fun losTextosDicenElDia() {
        assertEquals("Jueves", nombreDia(4))
        assertEquals("1 ejercicio", cuantosEjercicios(1))
        assertEquals("Sigue el jueves: 2 ejercicios.", textoQueSigue(DiaDelPlan(4, listOf(1, 2))))
    }
}
