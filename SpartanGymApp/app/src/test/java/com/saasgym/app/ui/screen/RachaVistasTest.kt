package com.saasgym.app.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Test

/** La ruta de recompensas y las bandas del calendario de racha. */
class RachaVistasTest {

    @Test
    fun laRutaSeLlenaHastaLaUltimaParada() {
        assertEquals(0.5f, avanceRuta(15, listOf(7, 15, 30)), 0.001f)
        assertEquals(1f, avanceRuta(40, listOf(7, 15, 30)), 0.001f)
        assertEquals(0f, avanceRuta(5, emptyList()), 0.001f)
    }

    @Test
    fun elResumenDiceLaProximaOQueGanasteTodas() {
        val camiseta = com.saasgym.app.network.RecompensaSocioResponse(
            recompensa = com.saasgym.app.network.RecompensaRachaResponse(titulo = "Camiseta del gym", dias = 15), diasFaltantes = 8)
        assertEquals("Próxima: Camiseta del gym", resumenRecompensas(camiseta))
        assertEquals("¡Ganaste todas las recompensas!", resumenRecompensas(null))
    }

    @Test
    fun losDiasSeguidosSeUnenEnUnaBanda() {
        val semana = listOf(null, "2026-12-01", "2026-12-02", "2026-12-03", "2026-12-04", "2026-12-05", "2026-12-06")
        val fue = setOf("2026-12-02", "2026-12-03", "2026-12-04", "2026-12-06")
        assertEquals(TramoBanda.NINGUNO, tramoBanda(semana, 0, fue))
        assertEquals(TramoBanda.NINGUNO, tramoBanda(semana, 1, fue))
        assertEquals(TramoBanda.INICIO, tramoBanda(semana, 2, fue))
        assertEquals(TramoBanda.MEDIO, tramoBanda(semana, 3, fue))
        assertEquals(TramoBanda.FIN, tramoBanda(semana, 4, fue))
        assertEquals(TramoBanda.SOLO, tramoBanda(semana, 6, fue))
    }

    @Test
    fun lasFaltasDicenCuantosDiasPuedesFaltarTodavia() {
        assertEquals("Puedes faltar 2 días este mes.", textoFaltas(0, 3))
        assertEquals("Puedes faltar 1 día más este mes.", textoFaltas(1, 3))
        assertEquals("No puedes faltar más este mes: una falta y pierdes tu racha.", textoFaltas(2, 3))
        assertEquals("Puedes faltar 2 días este mes.", textoFaltas(null, 3))
    }

    @Test
    fun laSemanaSeLeeSinCuentasRaras() {
        assertEquals("6 visitas · meta cumplida", textoSemana(6, 3))
        assertEquals("1 de 3 esta semana", textoSemana(1, 3))
    }
}
