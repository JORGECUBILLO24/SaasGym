package com.saasgym.app.ui.screen

import com.saasgym.app.network.DiaHorarioResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Horario del gimnasio en la app del socio: horas con AM/PM, días de la semana y calendario. */
class HorarioGymTest {

    @Test
    fun lasHorasSeMuestranConAmPm() {
        assertEquals("06:00 AM", hora12("06:00"))
        assertEquals("09:05 PM", hora12("21:05"))
        assertEquals("12:30 AM", hora12("00:30"))
        assertEquals("12:00 PM", hora12("12:00"))
        assertEquals("", hora12(null))
        assertEquals("", hora12("basura"))
    }

    @Test
    fun losDiasDeLaSemanaSeResumen() {
        assertEquals("Todos los días", textoDiasSemana(listOf("LU", "MA", "MI", "JU", "VI", "SA", "DO")))
        assertEquals("Lunes a viernes", textoDiasSemana(listOf("VI", "LU", "MA", "MI", "JU")))
        assertEquals("Lunes a sábado", textoDiasSemana(listOf("LU", "MA", "MI", "JU", "VI", "SA")))
        assertEquals("Ma a Ju", textoDiasSemana(listOf("MA", "MI", "JU")))
        assertEquals("Lu, Mi, Vi", textoDiasSemana(listOf("LU", "MI", "VI")))
        assertEquals("Sin días", textoDiasSemana(null))
    }

    @Test
    fun elCalendarioEmpiezaEnLunes() {
        // Diciembre de 2026 empieza en martes: dos celdas vacías (domingo y lunes).
        val celdas = celdasMes(2026, 11)
        assertEquals(42, celdas.size)
        // La semana empieza en lunes: el 1 de diciembre de 2026 es martes.
        assertNull(celdas[0])
        assertEquals("2026-12-01", celdas[1])
        assertEquals("2026-12-31", celdas[31])
        assertNull(celdas[32])
        assertEquals("diciembre de 2026", tituloMes(2026, 11))
    }

    @Test
    fun elMensajeDiceSiAbreOEstaCerrado() {
        assertEquals("Hoy abre de 06:00 AM a 09:00 PM",
            mensajeDia(DiaHorarioResponse(estado = "ABIERTO", apertura = "06:00", cierre = "21:00"), esHoy = true))
        assertEquals("Ese día el gimnasio está cerrado", mensajeDia(DiaHorarioResponse(estado = "CERRADO"), esHoy = false))
        assertEquals("El gimnasio aún no publicó el horario de hoy", mensajeDia(null, esHoy = true))
    }
}
