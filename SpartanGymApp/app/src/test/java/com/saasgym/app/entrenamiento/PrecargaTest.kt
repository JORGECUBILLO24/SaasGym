package com.saasgym.app.entrenamiento

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Un caso por cada nivel de la sección 4.2 del plan. */
class PrecargaTest {
    private val vezPasada = listOf(Marca(4000, 10), Marca(4250, 8))
    private val sugerida = Propuesta(4500, 6)

    private fun precargar(
        fila: Int, borrador: Propuesta? = null, hoy: List<Marca> = emptyList(),
        antes: List<Marca> = vezPasada, entrenador: Propuesta = sugerida, corporal: Boolean = false
    ) = precarga(fila, borrador, hoy, antes, entrenador, corporal)

    @Test
    fun primeroLoQueElSocioYaCambioEnEsaFila() {
        assertEquals(Propuesta(5000, 5), precargar(1, borrador = Propuesta(5000, 5), hoy = listOf(Marca(4100, 9))))
    }

    @Test
    fun despuesLaSerieDelMismoNumeroDeLaVezPasada() {
        assertEquals(Propuesta(4000, 10), precargar(1))
        assertEquals(Propuesta(4250, 8), precargar(2, hoy = listOf(Marca(6000, 3))))
    }

    @Test
    fun siLaVezPasadaHuboMenosSeriesLaAnteriorDeHoy() {
        assertEquals(Propuesta(6000, 3), precargar(3, hoy = listOf(Marca(4000, 10), Marca(6000, 3))))
        assertEquals(Propuesta(4250, 8), precargar(3)) // hoy todavía nada: la última de aquella vez
    }

    @Test
    fun laPrimeraVezLaSegundaSerieSigueALaDeHoy() {
        assertEquals(Propuesta(3000, 12), precargar(2, hoy = listOf(Marca(3000, 12)), antes = emptyList()))
    }

    @Test
    fun sinHistorialLoQueSugiereLaRutina() {
        assertEquals(sugerida, precargar(1, antes = emptyList()))
    }

    @Test
    fun sinPesoSugeridoSoloElPesoCorporalEmpiezaEnCero() {
        val soloReps = Propuesta(null, 12)
        assertEquals(Propuesta(0, 12), precargar(1, antes = emptyList(), entrenador = soloReps, corporal = true))
        assertNull(precargar(1, antes = emptyList(), entrenador = soloReps).pesoCentesimas)
        assertEquals(Propuesta(4500, 6), precargar(1, antes = emptyList(), corporal = true))
    }

    @Test
    fun laSugerenciaSeMuestraAparteSoloSiEsDistinta() {
        assertEquals(sugerida, sugerenciaDistinta(sugerida, Marca(4000, 10)))
        assertNull(sugerenciaDistinta(Propuesta(4000, 10), Marca(4000, 10)))
        assertNull(sugerenciaDistinta(Propuesta(null, 10), Marca(4000, 10)))
        assertEquals(Propuesta(null, 8), sugerenciaDistinta(Propuesta(null, 8), Marca(4000, 10)))
        assertNull(sugerenciaDistinta(Propuesta(null, null), Marca(4000, 10)))
        assertEquals(sugerida, sugerenciaDistinta(sugerida, null)) // la primera vez: de dónde sale el número
    }
}
