package com.saasgym.app.ui.screen

import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.network.DiaComidasResponse
import com.saasgym.app.network.ObjetivoFisicoResponse
import com.saasgym.app.network.ResumenDiaComidasResponse
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

/** La unidad elegida vale fuera de Entrenar, y sin IA ni comidas no se ofrece Comidas. */
class LibrasYComidasTest {

    @Test
    fun elProgresoComparaEnLaUnidadElegida() {
        val antes = ObjetivoFisicoResponse(pesoKg = 80.0, masaMagraKg = 60.0, grasaCorporalPct = 25.0)
        val ahora = ObjetivoFisicoResponse(pesoKg = 75.0, masaMagraKg = 61.0, grasaCorporalPct = 22.0)
        val libras = comparar(antes, ahora, Unidad.LB)
        assertEquals(listOf("lb", "%", "lb"), libras.map { it.unidad })
        assertEquals(176.4, libras[0].antes, 0.001)
        assertEquals(165.3, libras[0].ahora, 0.001)
        assertEquals(75.0, comparar(antes, ahora)[0].ahora, 0.001)
        assertEquals("88.2 lb", pesoEn(40.0, Unidad.LB))
        assertEquals("40 kg", pesoEn(40.0, Unidad.KG))
    }

    private fun comidas(iaDisponible: Boolean?, guardadas: Int, falla: Boolean = false) = runBlocking {
        hayComidasQueMostrar(apiFalsa { metodo, _ ->
            if (falla) throw java.io.IOException("sin red")
            when (metodo) {
                "comidasDelDia" -> Response.success(ResumenDiaComidasResponse(iaDisponible = iaDisponible))
                "diasDeComidas" -> Response.success(listOf(DiaComidasResponse(fecha = "2026-12-20", comidas = guardadas)))
                else -> Unit
            }
        }, hoy = "2026-12-23")
    }

    @Test
    fun sinIaYSinComidasGuardadasNoSeOfreceComidas() {
        assertFalse(comidas(iaDisponible = false, guardadas = 0))
        assertTrue(comidas(iaDisponible = false, guardadas = 2))
        assertTrue(comidas(iaDisponible = true, guardadas = 0))
        // Sin respuesta no se sabe: no se esconde nada.
        assertTrue(comidas(iaDisponible = false, guardadas = 0, falla = true))
    }
}
