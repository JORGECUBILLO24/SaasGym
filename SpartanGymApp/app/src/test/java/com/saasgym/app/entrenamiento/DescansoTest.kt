package com.saasgym.app.entrenamiento

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Se guarda la hora de fin, no una cuenta que baja: al volver a la app el tiempo es correcto. */
class DescansoTest {
    @Test
    fun duraLoQueDigaLaRutinaOSesentaSegundos() {
        assertEquals(90, Descanso.empezar(90, ahora = 1_000)!!.quedan(1_000))
        assertEquals(60, Descanso.empezar(null, ahora = 1_000)!!.quedan(1_000))
        assertNull(Descanso.empezar(0, ahora = 1_000)) // la rutina pide no descansar
    }

    @Test
    fun alVolverDespuesDeUnRatoElTiempoEsCorrecto() {
        val descanso = Descanso.empezar(90, ahora = 0)!!
        assertEquals(50, descanso.quedan(40_000))
        assertEquals(1, descanso.quedan(89_001)) // nunca dice 0 si aún falta
        assertFalse(descanso.termino(89_999))
        assertTrue(descanso.termino(90_000))
        assertEquals(0, descanso.quedan(500_000))
    }

    @Test
    fun sePuedeMoverQuinceSegundos() {
        val descanso = Descanso.empezar(60, ahora = 0)!!
        assertEquals(75, descanso.mover(15, ahora = 0).quedan(0))
        assertEquals(35, descanso.mover(-15, ahora = 10_000).quedan(10_000))
        assertTrue(descanso.mover(-15, ahora = 50_000).termino(50_000))
        // Ya terminó: sumar cuenta desde ahora, no desde la hora de fin vieja.
        assertEquals(15, descanso.mover(15, ahora = 300_000).quedan(300_000))
    }

    @Test
    fun soloAvisaSiSeVioTerminar() {
        val descanso = Descanso.empezar(60, ahora = 0)!!
        assertTrue(descanso.terminoEntre(antes = 59_500, ahora = 60_100))
        assertFalse(descanso.terminoEntre(antes = 60_100, ahora = 61_000)) // ya había avisado
        assertFalse(descanso.terminoEntre(antes = null, ahora = 90_000)) // terminó con la app fuera de pantalla
    }

    @Test
    fun seEscribeEnMinutosYSegundos() {
        assertEquals("0:09", tiempoDescanso(9))
        assertEquals("1:30", tiempoDescanso(90))
    }
}
