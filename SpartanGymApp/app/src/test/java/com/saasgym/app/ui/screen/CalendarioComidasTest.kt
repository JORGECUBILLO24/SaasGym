package com.saasgym.app.ui.screen

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** El calendario de Comidas: semana de lunes a domingo, títulos de fecha y días permitidos. */
class CalendarioComidasTest {

    @Test
    fun laSemanaEmpiezaEnLunesYTerminaEnDomingo() {
        // 19 dic 2026 es sábado.
        assertEquals("2026-12-14", lunesDe("2026-12-19"))
        assertEquals("2026-12-14", lunesDe("2026-12-14"))
        assertEquals("2026-12-14", lunesDe("2026-12-20"))
        assertEquals(listOf("2026-12-14", "2026-12-15", "2026-12-16", "2026-12-17", "2026-12-18", "2026-12-19", "2026-12-20"), semanaDe("2026-12-17"))
    }

    @Test
    fun cruzaMesesYAnios() {
        assertEquals("2027-01-01", sumarDias("2026-12-31", 1))
        assertEquals("2026-12-28", lunesDe("2027-01-02"))
        assertEquals("2024-02-29", sumarDias("2024-02-28", 1))
    }

    @Test
    fun nombresDeDiaYTitulo() {
        assertEquals("Sáb", diaCorto("2026-12-19"))
        assertEquals("19", numeroDia("2026-12-19"))
        assertEquals("Hoy · sábado 19 de diciembre", tituloFecha("2026-12-19", hoy = "2026-12-19"))
        assertEquals("Ayer · viernes 18 de diciembre", tituloFecha("2026-12-18", hoy = "2026-12-19"))
        assertEquals("Lunes 14 de diciembre", tituloFecha("2026-12-14", hoy = "2026-12-19"))
        assertEquals("Miércoles 31 de diciembre de 2025", tituloFecha("2025-12-31", hoy = "2026-01-05"))
    }

    @Test
    fun soloHoyYLosUltimos30Dias() {
        assertTrue(diaElegible("2026-12-19", hoy = "2026-12-19"))
        assertTrue(diaElegible("2026-11-19", hoy = "2026-12-19"))
        assertFalse(diaElegible("2026-11-18", hoy = "2026-12-19"))
        assertFalse(diaElegible("2026-12-20", hoy = "2026-12-19"))
    }

    @Test
    fun elCalendarioNoCorreUnDiaPorLaZonaHoraria() {
        // Managua es UTC-6: un error de zona haría que el 19 se lea como el 18.
        val original = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("America/Managua"))
            assertEquals("2026-12-19", isoDeUtc(utcDe("2026-12-19")))
            assertEquals("2027-01-01", isoDeUtc(utcDe("2027-01-01")))
        } finally {
            java.util.TimeZone.setDefault(original)
        }
    }

    @Test
    fun fechasMalFormadasNoRompenLaPantalla() {
        assertEquals(null, partesIso("2026-13-01"))
        assertEquals(null, partesIso("abc"))
        assertEquals(null, partesIso(""))
        assertEquals(null, partesIso(null))
        assertEquals(Triple(2026, 12, 20), partesIso("2026-12-20T17:05:00"))
        // Con una fecha rara de la API se usa hoy en vez de cerrar la app.
        calendarioDe("no-es-fecha")
        utcDe("2026-02")
    }

    @Test
    fun estadosDelObjetivoConColorFijo() {
        assertEquals(NivelSalud.BIEN, nivelImc("Peso normal"))
        assertEquals(NivelSalud.ATENCION, nivelImc("Sobrepeso"))
        assertEquals(NivelSalud.ALTO, nivelImc("Obesidad grado I"))
        assertEquals(NivelSalud.BIEN, nivelGrasa("En forma"))
        assertEquals(NivelSalud.ALTO, nivelGrasa("Elevado"))
        assertTrue(estrategiaDe("BAJAR_PESO").contains("déficit"))
    }
}
