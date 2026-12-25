package com.saasgym.app.ui.screen

import com.saasgym.app.network.TipoMembresiaResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Comidas y la foto física dependen del plan: qué se bloquea y qué se le dice al socio. */
class FuncionesPlanTest {

    private val basico = TipoMembresiaResponse(id = 1, nombre = "Básico", incluyeComidas = false, incluyeFotoFisico = false)
    private val completo = TipoMembresiaResponse(id = 2, nombre = "Completo", incluyeComidas = true, incluyeFotoFisico = true)

    @Test
    fun comidasVaConCandadoSoloSiOtroPlanLaTiene() {
        val planes = listOf(basico, completo)
        assertTrue(comidasConCandado(basico, sinPlan = false, tipos = planes))
        assertTrue(comidasConCandado(null, sinPlan = true, tipos = planes))
        assertFalse(comidasConCandado(completo, sinPlan = false, tipos = planes))
        // Ningún plan la ofrece: no se anuncia algo que no se puede tener.
        assertFalse(comidasConCandado(basico, sinPlan = false, tipos = listOf(basico)))
    }

    @Test
    fun conUnaApiAnteriorNoSeBloqueaNada() {
        val sinDato = TipoMembresiaResponse(id = 3, nombre = "Mensual")
        assertFalse(comidasConCandado(sinDato, sinPlan = false, tipos = listOf(sinDato)))
        assertFalse(comidasConCandado(null, sinPlan = false, tipos = null))
    }

    @Test
    fun elPlanDiceLasFuncionesQueAbre() {
        assertEquals(listOf("Comidas con foto y calorías", "Análisis físico con foto"), completo.funciones())
        assertEquals(emptyList<String>(), basico.funciones())
        assertEquals(emptyList<String>(), null.funciones())
    }
}
