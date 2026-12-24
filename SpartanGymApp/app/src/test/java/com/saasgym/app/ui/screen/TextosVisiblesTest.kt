package com.saasgym.app.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Lo que llega de la API se escribe como se lee. */
class TextosVisiblesTest {
    @Test
    fun elTipoDeRutinaLlevaTilde() {
        assertEquals("Definición", tipoLegible("Definicion"))
        assertEquals("Fuerza", tipoLegible("Fuerza"))
        assertNull(tipoLegible(null))
    }

    @Test
    fun elPlanNoRepiteLaPalabraMembresia() {
        assertEquals("Mensual", nombreDePlan("Membresía Mensual"))
        assertEquals("Anual", nombreDePlan("membresia anual"))
        assertEquals("Plan Fuerza", nombreDePlan("Plan Fuerza"))
        assertEquals("Sin plan activo", nombreDePlan("Sin Membresía Activa"))
        assertNull(nombreDePlan("  "))
    }
}
