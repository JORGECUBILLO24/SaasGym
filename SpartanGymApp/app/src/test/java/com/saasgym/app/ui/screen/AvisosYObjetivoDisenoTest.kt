package com.saasgym.app.ui.screen

import com.saasgym.app.network.NotificacionResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AvisosYObjetivoDisenoTest {

    private fun aviso(id: String, fecha: String?) = NotificacionResponse(id = id, titulo = id, fechaCreacion = fecha)

    @Test
    fun losAvisosSeAgrupanPorDiaDelMasRecienteAlMasAntiguo() {
        val grupos = avisosPorDia(listOf(
            aviso("a", "2026-12-18T09:00:00"),
            aviso("b", "2026-12-19T08:47:00"),
            aviso("c", null),
            aviso("d", "2026-12-19T10:20:00")
        ))
        assertEquals(listOf("2026-12-19", "2026-12-18", null), grupos.map { it.first })
        // Dentro del día, el más reciente primero.
        assertEquals(listOf("d", "b"), grupos[0].second.map { it.id })
        assertEquals(listOf("c"), grupos[2].second.map { it.id })
    }

    @Test
    fun diaDelAvisoSoloConFechaValida() {
        assertEquals("2026-12-19", diaDelAviso("2026-12-19T10:20:00"))
        assertNull(diaDelAviso("ayer"))
        assertNull(diaDelAviso(null))
    }

    @Test
    fun laEscalaDelImcVaDe15A40() {
        assertEquals(0f, posicionImc(12.0), 0.001f)
        assertEquals(0.34f, posicionImc(23.5), 0.001f)
        assertEquals(1f, posicionImc(45.0), 0.001f)
    }

    @Test
    fun laEstrategiaCortaCabeEnLaTarjetaAngosta() {
        listOf("BAJAR_PESO", "GANAR_MUSCULO", "CUERPO_ATLETICO", null).forEach {
            assert(estrategiaCorta(it).length <= 18) { "Muy largo: ${estrategiaCorta(it)}" }
        }
        assertEquals("Déficit moderado", estrategiaCorta("BAJAR_PESO"))
    }

    @Test
    fun cadaNivelDeActividadTieneSuDescripcion() {
        assertEquals(5, ACTIVIDADES.size)
        assertEquals("Entreno 3 o 4 días por semana", detalleActividad("MODERADA"))
        assertEquals("Casi no hago ejercicio", detalleActividad("SEDENTARIA"))
    }
}
