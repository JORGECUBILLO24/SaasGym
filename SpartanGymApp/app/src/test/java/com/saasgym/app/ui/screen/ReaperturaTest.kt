package com.saasgym.app.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaperturaTest {
    @Test
    fun laRutinaElegidaSigueSiendoLaMismaSiCambiaElOrden() {
        assertEquals(0, indiceDeRutina(listOf("r1"), "r1"))
        assertEquals(1, indiceDeRutina(listOf("r2", "r1"), "r1")) // llegó una rutina nueva
        assertEquals(0, indiceDeRutina(listOf("r2", "r1"), null))
        assertEquals(-1, indiceDeRutina(listOf("r2"), "r1")) // ya no está: no se cambia por otra
    }

    @Test
    fun conLaSesionVencidaNoSeQuedaEnLaPantallaRestaurada() {
        assertTrue(quedoSinSesion(haySesion = false, pantalla = "usuario"))
        assertTrue(quedoSinSesion(haySesion = false, pantalla = "entrenador"))
        assertFalse(quedoSinSesion(haySesion = false, pantalla = "inicio"))
        assertFalse(quedoSinSesion(haySesion = true, pantalla = "usuario"))
    }
}
