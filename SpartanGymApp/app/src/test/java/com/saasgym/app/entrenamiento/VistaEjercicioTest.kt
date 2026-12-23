package com.saasgym.app.entrenamiento

import com.saasgym.app.datos.DatosEntrenamiento
import com.saasgym.app.datos.SerieLocal
import com.saasgym.app.network.EjercicioRutinaResponse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Qué filas se ven, cuál toca ahora y qué dice cada texto. */
class VistaEjercicioTest {
    private val press = EjercicioRutinaResponse(ejercicioId = 25, ejercicio = "Press de banca", tipoEjercicio = "Fuerza",
        equipo = "Barra", series = 3, repeticiones = 8, pesoSugeridoKg = 42.5)

    private fun serie(id: String, numero: Int, peso: Int, reps: Int, ejercicio: Long = 25) =
        SerieLocal(id, "g", "u", "x", ejercicio, numero, peso, reps, 0)

    private fun datos(vararg series: SerieLocal, antes: List<Marca> = listOf(Marca(4000, 10), Marca(4000, 9), Marca(4000, 8))) =
        DatosEntrenamiento(series = series.toList(), vezPasada = mapOf(25L to antes))

    @Test
    fun salenLasSeriesPlaneadasYTocaLaPrimera() {
        val vista = vistaDe(press, datos(), objetivo = null) { null }
        assertEquals(listOf(1, 2, 3), vista.filas.map { it.numero })
        assertEquals(1, vista.actual?.numero)
        assertEquals(listOf(Propuesta(4000, 10), Propuesta(4000, 9), Propuesta(4000, 8)), vista.filas.map { it.propuesta })
        assertEquals(Marca(4000, 10), vista.vezPasada)
        assertEquals(Propuesta(4250, 8), vista.sugerida)
    }

    @Test
    fun noSeSugiereLoQueLasSeriesYaDicen() {
        assertNull(vistaDe(press, datos(antes = emptyList()), null) { null }.sugerida)
        // Solo repeticiones, y las filas ya van con esas.
        val soloReps = press.copy(pesoSugeridoKg = null, repeticiones = 10)
        assertNull(vistaDe(soloReps, datos(antes = listOf(Marca(4000, 10))), null) { null }.sugerida)
    }

    @Test
    fun conTodasHechasNoQuedaSugerencia() {
        val hechas = datos(serie("a", 1, 4000, 10), serie("b", 2, 4000, 10), serie("c", 3, 4000, 8))
        assertNull(vistaDe(press, hechas, null) { null }.sugerida)
    }

    @Test
    fun lasGuardadasSeRenumeranSinHuecos() {
        val vista = vistaDe(press, datos(serie("a", 1, 4000, 10), serie("c", 3, 4250, 9), serie("otra", 1, 1, 1, ejercicio = 30)), null) { null }
        assertEquals(listOf("a", "c", null), vista.filas.map { it.serie?.id })
        assertEquals(listOf(1, 2, 3), vista.filas.map { it.numero })
        assertEquals(3, vista.actual?.numero)
        assertEquals(Marca(4000, 8), vista.vezPasada) // la de la fila que toca
    }

    @Test
    fun alTerminarNoTocaNingunaYSePuedeAgregarOtra() {
        val hechas = datos(serie("a", 1, 4000, 10), serie("b", 2, 4000, 10), serie("c", 3, 4000, 8))
        assertNull(vistaDe(press, hechas, null) { null }.actual)
        val conOtra = vistaDe(press, hechas, objetivo = 4) { null }
        assertEquals(4, conOtra.filas.size)
        assertEquals(Propuesta(4000, 8), conOtra.actual?.propuesta) // la vez pasada hubo tres: sigue la de hoy
    }

    @Test
    fun loQueElSocioCambioSoloValeEnSuFila() {
        val vista = vistaDe(press, datos(), null) { fila -> Propuesta(6000, 5).takeIf { fila == 2 } }
        assertEquals(listOf(Propuesta(4000, 10), Propuesta(6000, 5), Propuesta(4000, 8)), vista.filas.map { it.propuesta })
    }

    @Test
    fun siLaRutinaNoDiceCuantasSaleUna() {
        assertEquals(1, vistaDe(press.copy(series = null), datos(), null) { null }.filas.size)
        assertEquals(1, vistaDe(press.copy(series = 0), datos(), null) { null }.filas.size)
        assertEquals(50, vistaDe(press.copy(series = 99), datos(), null) { null }.filas.size)
    }

    @Test
    fun soloFuerzaYFuncionalAnotanSeries() {
        assertTrue(press.anotaSeries)
        assertTrue(press.copy(tipoEjercicio = "Funcional").anotaSeries)
        assertTrue(press.copy(tipoEjercicio = null).anotaSeries)
        // La app del entrenador manda series y repeticiones en todos los tipos: manda el tipo.
        for (tipo in listOf("Cardio", "Movilidad", "Estiramiento", "cardio")) assertFalse(tipo, press.copy(tipoEjercicio = tipo).anotaSeries)
    }

    @Test
    fun lasMancuernasAvisanQueElPesoEsDeUna() {
        assertEquals("Peso de una mancuerna", etiquetaPeso("Mancuerna"))
        assertEquals("Peso", etiquetaPeso("Barra"))
        assertEquals("Peso", etiquetaPeso(null))
    }

    @Test
    fun seEmpiezaPorElPrimeroSinCompletar() {
        val ejercicios = listOf(press, press.copy(ejercicioId = 30), press.copy(ejercicioId = 40))
        assertEquals(30L, primerPendiente(ejercicios, setOf(25)))
        assertEquals(25L, primerPendiente(ejercicios, setOf(25, 30, 40)))
        assertNull(primerPendiente(emptyList(), emptySet()))
    }

    @Test
    fun elEstadoDeLaSubidaSiempreSeVe() {
        assertEquals("Todo subido", textoEstadoSubida(estadoSubida(porSubir = 0, detenidas = 0, corriendo = false, fallo = false), 0))
        assertEquals("Guardado en el celular · 2 por subir", textoEstadoSubida(estadoSubida(2, 0, corriendo = false, fallo = false), 2))
        assertEquals("Subiendo…", textoEstadoSubida(estadoSubida(2, 0, corriendo = true, fallo = false), 2))
        assertEquals("No se pudo subir · 2 en el celular", textoEstadoSubida(estadoSubida(2, 0, corriendo = false, fallo = true), 2))
        assertEquals(EstadoSubida.FALLO, estadoSubida(0, 1, corriendo = false, fallo = false)) // la API rechazó una
        assertEquals(EstadoSubida.TODO_SUBIDO, estadoSubida(0, 0, corriendo = true, fallo = true)) // sin nada pendiente no hay fallo
    }

    @Test
    fun laSugerenciaSeEscribeConLoQueTrae() {
        assertEquals("42.5 kg × 8", textoPropuesta(Propuesta(4250, 8), Unidad.KG))
        assertEquals("8 repeticiones", textoPropuesta(Propuesta(null, 8), Unidad.KG))
        assertEquals("42.5 kg", textoPropuesta(Propuesta(4250, null), Unidad.KG))
        assertEquals("—", textoPropuesta(Propuesta(null, null), Unidad.KG))
    }
}
