package com.saasgym.app.ui.screen

import com.saasgym.app.network.AsistenciaHistorialResponse
import com.saasgym.app.network.ControlBiometricoResponse
import com.saasgym.app.network.DiaComidasResponse
import com.saasgym.app.network.ObjetivoFisicoResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Progreso: racha por asistencia, semanas con visitas, antes y ahora, archivo. */
class ProgresoArchivoTest {

    private val hoy = "2026-12-19" // sábado

    private fun dia(fecha: String, kcal: Int, comidas: Int, pct: Int?) = fecha to DiaComidasResponse(fecha, kcal, comidas, pct)

    private val dias = mapOf(
        dia("2026-12-14", 1800, 3, 99),   // lunes: en meta
        dia("2026-12-15", 2300, 4, 127),  // martes: pasado
        dia("2026-12-16", 900, 1, 50),    // miércoles: bajo
        dia("2026-12-18", 1700, 2, 94),   // viernes: en meta
        dia("2026-12-19", 1600, 2, 88),   // hoy: en meta
        dia("2026-12-10", 2000, 3, 110)   // semana pasada: pasado
    )

    private val pesos = listOf(
        ControlBiometricoResponse(fechaRegistro = "2026-12-08T08:00:00", pesoKg = 66.0),
        ControlBiometricoResponse(fechaRegistro = "2026-12-15T08:00:00", pesoKg = 65.2),
        ControlBiometricoResponse(fechaRegistro = "2026-12-18T08:00:00", pesoKg = 64.6)
    )

    private val entradas = listOf(
        AsistenciaHistorialResponse("2026-12-19T07:10:00", "Permitido"),
        AsistenciaHistorialResponse("2026-12-18T18:00:00", "Permitido"),
        AsistenciaHistorialResponse("2026-12-18T19:30:00", "Permitido"),  // dos entradas el mismo día = 1 visita
        AsistenciaHistorialResponse("2026-12-17T18:00:00", "Denegado"),   // rechazada: no cuenta
        AsistenciaHistorialResponse("2026-12-16T18:00:00", "Permitido"),
        AsistenciaHistorialResponse("2026-12-09T18:00:00", "Permitido")
    )

    @Test
    fun soloCuentanLasEntradasPermitidasUnaPorDia() {
        assertEquals(setOf("2026-12-19", "2026-12-18", "2026-12-16", "2026-12-09"), diasConAsistencia(entradas))
    }

    @Test
    fun laRachaSeGanaConUnaSemanaYSePierdeConTresFaltasEnElMes() {
        val visitas = diasConAsistencia(entradas)
        // Fue el 9 y faltó el 10, 11 y 12: se cortó. Desde el 16 lleva 3 días (el 17 fue rechazado), sin ganarla aún.
        assertEquals(0, rachaAsistencia(visitas, hoy))
        val semana = (1..7).map { "2026-12-%02d".format(it) }.toSet()
        assertEquals(7, rachaAsistencia(semana, "2026-12-07"))   // 7 días de ir: se gana
        assertEquals(0, rachaAsistencia(semana - "2026-12-07", "2026-12-07"))  // hoy aún no va: lleva 6
        assertEquals(7, rachaAsistencia(semana, "2026-12-10"))   // dos faltas (8 y 9): la conserva
        assertEquals(0, rachaAsistencia(semana, "2026-12-11"))   // tercera falta del mes (10): la pierde
        // Las faltas vuelven a cero al empezar el mes: 2 en noviembre y 2 en diciembre no la cortan.
        val cambioDeMes = setOf("2026-11-24", "2026-11-25", "2026-11-26", "2026-11-28", "2026-11-30", "2026-12-03", "2026-12-04")
        assertEquals(7, rachaAsistencia(cambioDeMes, "2026-12-04"))
    }

    @Test
    fun elMensajeDeLaRachaHablaDeFaltasNoDeDiasSeguidos() {
        assertEquals("Te faltan 3 días de ir para encender tu llama.", mensajeRacha(0, false, 0, 3, 3))
        assertEquals("Ve una semana al gym para encender tu llama.", mensajeRacha(0, false, null, null, null))
        assertEquals("Si hoy no vienes, cuenta como falta.", mensajeRacha(9, false, 0, 3, 0))
        assertEquals("Si hoy no vienes, pierdes tu racha a fin de día.", mensajeRacha(9, false, 2, 3, 0))
        assertEquals("Hoy ya entrenaste. ¡Sigue así!", mensajeRacha(9, true, 2, 3, 0))
    }

    @Test
    fun elPrecioConDescuentoRedondeaComoLaApi() {
        assertEquals(1035.0, com.saasgym.app.network.precioConDescuento(1150.0, 10)!!, 0.001)
        assertEquals(283.33, com.saasgym.app.network.precioConDescuento(333.33, 15)!!, 0.001)
        assertEquals(1150.0, com.saasgym.app.network.precioConDescuento(1150.0, null)!!, 0.001)
    }

    @Test
    fun laLlamaCreceConLaRachaYCambiaALos15YA30() {
        assertEquals(0f, intensidadLlama(0), 0.001f)
        assertTrue(intensidadLlama(1) < intensidadLlama(10))
        assertEquals(1f, intensidadLlama(30), 0.001f)
        assertEquals(NivelLlama.APAGADA, nivelDeRacha(0))
        assertEquals(NivelLlama.ENCENDIDA, nivelDeRacha(14))
        assertEquals(NivelLlama.EPICA, nivelDeRacha(15))
        assertEquals(NivelLlama.LEGENDARIA, nivelDeRacha(30))
        // Cada nivel es más grande que el anterior.
        assertTrue(NivelLlama.ENCENDIDA.tamano < NivelLlama.EPICA.tamano && NivelLlama.EPICA.tamano < NivelLlama.LEGENDARIA.tamano)
        assertEquals(14, diasParaSiguienteNivel(1))
        assertEquals(1, diasParaSiguienteNivel(29))
        assertNull(diasParaSiguienteNivel(30))
        assertTrue(subioDeNivelHoy(15, fueHoy = true))
        assertTrue(!subioDeNivelHoy(15, fueHoy = false) && !subioDeNivelHoy(16, fueHoy = true))
    }

    @Test
    fun elCalendarioDelMesEmpiezaEnLunes() {
        val semanas = semanasDelMes("2026-12-19")
        // Diciembre 2026 empieza en martes y termina en jueves: 5 semanas.
        assertEquals(5, semanas.size)
        assertEquals(listOf(null, "2026-12-01"), semanas[0].take(2))
        assertEquals("2026-12-31", semanas.last()[3])
        assertNull(semanas.last()[4])
        assertTrue(semanas.all { it.size == 7 })
    }

    @Test
    fun cadaDiaTieneUnEstadoSegunSuMeta() {
        assertEquals(EstadoDia.EN_META, estadoDia(dias["2026-12-14"]))
        assertEquals(EstadoDia.PASADO, estadoDia(dias["2026-12-15"]))
        assertEquals(EstadoDia.BAJO, estadoDia(dias["2026-12-16"]))
        assertEquals(EstadoDia.SIN_REGISTRO, estadoDia(dias["2026-12-17"]))
        assertEquals(EstadoDia.EN_META, estadoDia(DiaComidasResponse("2026-12-17", 500, 1, null)))
    }

    @Test
    fun lasSemanasTraenComidasPesoYVisitas() {
        val semanas = resumenSemanas(dias, pesos, hoy, semanas = 3, asistencia = diasConAsistencia(entradas))
        assertEquals(listOf("2026-12-14", "2026-12-07", "2026-11-30"), semanas.map { it.lunes })
        val actual = semanas[0]
        assertEquals(3, actual.visitas)
        assertEquals(5, actual.diasRegistrados)
        assertEquals(3, actual.diasEnMeta)
        assertEquals(1, actual.diasPasados)
        assertEquals(64.6, actual.pesoCierre!!, 0.001)
        assertEquals(1, semanas[1].visitas)
        assertNull(semanas[2].kcalPromedio)
        assertEquals(listOf("2026-12-14", "2026-12-07"), semanasVisibles(semanas, hoy).map { it.lunes })
    }

    @Test
    fun laMetaSemanalSaleDeCuantoEntrena() {
        assertEquals(3, metaSemanal("MODERADA"))
        assertEquals(5, metaSemanal("INTENSA"))
        assertEquals(3, metaSemanal(null))
    }

    @Test
    fun antesYAhoraSegunElObjetivo() {
        val antes = ObjetivoFisicoResponse(objetivo = "BAJAR_PESO", pesoKg = 80.0, grasaCorporalPct = 28.0, masaMagraKg = 57.6)
        val ahora = ObjetivoFisicoResponse(objetivo = "BAJAR_PESO", pesoKg = 76.0, grasaCorporalPct = 25.0, masaMagraKg = 57.0)
        val c = comparar(antes, ahora)
        assertEquals(listOf("Peso", "Grasa", "Masa magra"), c.map { it.nombre })
        assertEquals(true, c[0].favorable)   // bajó de peso buscando bajar
        assertEquals(true, c[1].favorable)   // bajó la grasa
        assertEquals(false, c[2].favorable)  // perdió masa magra
        val musculo = comparar(antes.copy(objetivo = "GANAR_MUSCULO"), ahora.copy(objetivo = "GANAR_MUSCULO", pesoKg = 82.0))
        assertEquals(true, musculo[0].favorable)
        assertNull(comparar(antes, ahora.copy(objetivo = "CUERPO_ATLETICO"))[0].favorable)
    }

    @Test
    fun rangoDeSemanaYDiaDeLaApi() {
        assertEquals("14–20 dic", rangoSemana("2026-12-14"))
        assertEquals("28 dic – 3 ene", rangoSemana("2026-12-28"))
        assertEquals("2026-12-19", diaDe("2026-12-19T20:15:22.4"))
        assertNull(diaDe("sin fecha"))
    }
}
