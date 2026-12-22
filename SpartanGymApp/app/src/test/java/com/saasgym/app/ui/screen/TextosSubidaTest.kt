package com.saasgym.app.ui.screen

import com.saasgym.app.datos.SinSubir
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextosSubidaTest {
    @Test
    fun soloAvisaSiFaltaAlgo() {
        assertNull(textoPorSubir(0))
        assertEquals("Guardado en el celular · 2 por subir", textoPorSubir(2))
        assertNull(textoDetenidos(SinSubir(), SinSubir(porSubir = 3), null))
        assertNull(textoCierreConPendientes(series = 0, checks = 0))
    }

    @Test
    fun loRechazadoDistingueSeriesDeChecks() {
        val motivo = "Ese ejercicio no pertenece a esta rutina."
        assertEquals("No se pudo subir 1 check. $motivo", textoDetenidos(SinSubir(), SinSubir(detenidos = 1), motivo))
        assertEquals("No se pudo subir 2 series.", textoDetenidos(SinSubir(detenidos = 2), SinSubir(), " "))
        assertEquals("No se pudo subir 1 serie y 2 checks.", textoDetenidos(SinSubir(detenidos = 1), SinSubir(detenidos = 2), null))
    }

    @Test
    fun alCerrarSesionDiceQueFaltaYQuePasaConEso() {
        val despues = " Si cierras igual, lo que falta queda oculto en este celular y se sube cuando vuelvas a entrar con tu cuenta."
        assertEquals("Tienes 6 series sin subir.$despues", textoCierreConPendientes(6, 0))
        assertEquals("Tienes 1 check sin subir.$despues", textoCierreConPendientes(0, 1))
        assertEquals("Tienes 1 serie y 3 checks sin subir.$despues", textoCierreConPendientes(1, 3))
    }
}
