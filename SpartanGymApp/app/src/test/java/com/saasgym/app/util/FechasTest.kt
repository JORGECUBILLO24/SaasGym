package com.saasgym.app.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FechasTest {

    @Test
    fun fechaDeLaApiEnTextoLegible() {
        assertEquals("14 dic 2026", fechaLegible("2026-12-14"))
        assertEquals("1 ene 2027", fechaLegible("2027-01-01T08:00:00"))
        assertNull(fechaLegible(null))
        assertNull(fechaLegible("—"))
        assertNull(fechaLegible("2026-13-01"))
    }

    @Test
    fun horaEnFormatoDoceHoras() {
        assertEquals("12:05 a. m.", horaLegible("2026-12-14T00:05:00"))
        assertEquals("7:10 a. m.", horaLegible("2026-12-14T07:10:59.5"))
        assertEquals("12:00 p. m.", horaLegible("2026-12-14T12:00:00"))
        assertEquals("7:37 p. m.", horaLegible("2026-11-16T19:37:53.08"))
        assertNull(horaLegible("2026-12-14"))
    }

    @Test
    fun conLaZonaEscritaSeLeeLaHoraDelGimnasio() {
        // Así la manda la API desde fix/finanzas-membresias; esta versión de la app ya la entendía.
        assertEquals("20 dic 2026 · 8:15 p. m.", fechaHoraLegible("2026-12-20T20:15:00-06:00"))
        assertEquals("20 dic 2026 · 8:15 p. m.", fechaHoraLegible("2026-12-20T20:15:33.120456-06:00"))
    }

    @Test
    fun fechaYHoraJuntas() {
        assertEquals("16 nov 2026 · 7:37 p. m.", fechaHoraLegible("2026-11-16T19:37:53"))
        assertEquals("16 nov 2026", fechaHoraLegible("2026-11-16"))
    }
}
