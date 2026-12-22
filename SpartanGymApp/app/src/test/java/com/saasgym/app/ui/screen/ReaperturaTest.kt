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
        assertTrue(quedoSinSesion(haySesion = false, hayCuenta = true, pantalla = "usuario"))
        assertTrue(quedoSinSesion(haySesion = false, hayCuenta = true, pantalla = "entrenador"))
        assertFalse(quedoSinSesion(haySesion = false, hayCuenta = true, pantalla = "inicio"))
        assertFalse(quedoSinSesion(haySesion = true, hayCuenta = true, pantalla = "usuario"))
    }

    @Test
    fun siVenceMientrasEntrenaNoLoSacaDeLaPantalla() {
        assertFalse(quedoSinSesion(haySesion = false, hayCuenta = true, pantalla = "entrenar"))
        assertFalse(quedoSinSesion(haySesion = false, hayCuenta = true, pantalla = "sin_conexion"))
        // Cerró sesión: ya no hay datos con los que entrenar.
        assertTrue(quedoSinSesion(haySesion = false, hayCuenta = false, pantalla = "entrenar"))
        assertTrue(quedoSinSesion(haySesion = false, hayCuenta = false, pantalla = "sin_conexion"))
    }

    @Test
    fun alTerminarVuelveDeDondeVino() {
        assertEquals("usuario", alSalirDeEntrenar(haySesion = true, sinConexion = false))
        assertEquals("inicio", alSalirDeEntrenar(haySesion = false, sinConexion = false)) // venció: a iniciar sesión
        assertEquals("sin_conexion", alSalirDeEntrenar(haySesion = false, sinConexion = true))
    }
}
