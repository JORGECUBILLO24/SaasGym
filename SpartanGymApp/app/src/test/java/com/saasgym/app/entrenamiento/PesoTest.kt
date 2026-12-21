package com.saasgym.app.entrenamiento

import com.saasgym.app.entrenamiento.Unidad.KG
import com.saasgym.app.entrenamiento.Unidad.LB
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** El peso se guarda en centésimas de kilo; las libras son solo la forma de verlo y escribirlo. */
class PesoTest {
    @Test
    fun lasLibrasVanYVuelvenEnTodoElRango() {
        for (decimas in 0..22046) {
            val texto = if (decimas % 10 == 0) "${decimas / 10}" else "${decimas / 10}.${decimas % 10}"
            assertEquals(texto, textoPeso(leerPeso(texto, LB)!!, LB))
        }
    }

    @Test
    fun seRedondeaDeMitadHaciaArriba() {
        assertEquals(2041, leerPeso("45", LB)) // 20.411657 kg
        assertEquals("45", textoPeso(2041, LB))
        assertEquals("88.2", textoPeso(4000, LB))
    }

    @Test
    fun losCerosSobrantesNoSeVen() {
        assertEquals("40", textoPeso(4000, KG))
        assertEquals("42.5", textoPeso(4250, KG))
        assertEquals("41.25", textoPeso(4125, KG))
        assertEquals("0.05", textoPeso(5, KG))
    }

    @Test
    fun seAceptaPuntoOComaYNadaMas() {
        assertEquals(4250, leerPeso("42,5", KG))
        assertEquals(4250, leerPeso(" 42.50 ", KG))
        assertEquals(0, leerPeso("0", KG))
        assertEquals(100_000, leerPeso("1000", KG))
        for (malo in listOf("", ".", "-1", "1000.01", "42.555", "4 2", "1e3", "abc", "99999999999999")) assertNull(malo, leerPeso(malo, KG))
        assertNull(leerPeso("88.25", LB))
        assertNull(leerPeso("2204.7", LB)) // ya pasa de 1000 kg
    }

    @Test
    fun guardarSinTocarConservaLosKilosOriginales() {
        // 40 kg se ven como 88.2 lb; convertirlas daría 40.01 kg.
        assertEquals(4001, leerPeso("88.2", LB))
        assertEquals(4000, pesoEscrito("88.2", LB, anterior = 4000))
        assertEquals(4082, pesoEscrito("90", LB, anterior = 4000))
        assertEquals(4082, pesoEscrito("90", LB, anterior = null))
        assertNull(pesoEscrito("", LB, anterior = 4000))
    }

    @Test
    fun masYMenosLlevanAlSiguienteMultiplo() {
        assertEquals(4250, subirPeso(4100, KG))
        assertEquals(4000, bajarPeso(4100, KG))
        assertEquals(4250, subirPeso(4000, KG))
        assertEquals(3750, bajarPeso(4000, KG))
        assertEquals("90", textoPeso(subirPeso(4000, LB), LB)) // 88.2 lb
        assertEquals("85", textoPeso(bajarPeso(4000, LB), LB))
        assertEquals("95", textoPeso(subirPeso(subirPeso(4000, LB), LB), LB))
    }

    @Test
    fun elPesoNoBajaDeCeroNiPasaDeMil() {
        assertEquals(0, bajarPeso(100, KG))
        assertEquals(0, bajarPeso(0, KG))
        assertEquals(0, bajarPeso(0, LB))
        assertEquals(100_000, subirPeso(100_000, KG))
        assertEquals(100_000, subirPeso(99_900, KG))
        var libras = 0
        repeat(600) { libras = subirPeso(libras, LB) }
        assertEquals("2204.6", textoPeso(libras, LB))
    }

    @Test
    fun sinPesoTodaviaElPrimerToqueParteDeCero() {
        assertEquals(250, subirPeso(null, KG))
        assertEquals("5", textoPeso(subirPeso(null, LB), LB))
        assertEquals(0, bajarPeso(null, KG))
    }

    @Test
    fun lasRepeticionesVanDeUnaAQuinientas() {
        assertEquals(11, subirRepeticiones(10))
        assertEquals(500, subirRepeticiones(500))
        assertEquals(1, bajarRepeticiones(1))
        assertEquals(1, subirRepeticiones(null))
        assertEquals(1, bajarRepeticiones(null))
        assertEquals(12, leerRepeticiones(" 12 "))
        for (malo in listOf("", "0", "501", "1.5", "-3")) assertNull(malo, leerRepeticiones(malo))
    }

    @Test
    fun cadaMarcaSeLeeEnLaUnidadElegida() {
        assertEquals("40 kg × 10", textoMarca(Marca(4000, 10), KG))
        assertEquals("88.2 lb × 10", textoMarca(Marca(4000, 10), LB))
        assertEquals("Sin peso × 12", textoMarca(Marca(0, 12), KG))
        assertEquals("40 kilos por 10", marcaHablada(Marca(4000, 10), KG))
        assertEquals("sin peso por 12", marcaHablada(Marca(0, 12), LB))
    }
}
