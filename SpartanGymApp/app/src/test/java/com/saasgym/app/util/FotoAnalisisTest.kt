package com.saasgym.app.util

import android.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Test

class FotoAnalisisTest {

    @Test
    fun elMuestreoDejaElLadoMayorEn1024PxOMas() {
        // Mayor potencia de 2 que no baja el lado mayor de 1024 px:
        // 4000 / 2 = 2000 sí, 4000 / 4 = 1000 ya no -> 2.  4096 / 4 = 1024 sí, / 8 no -> 4.
        assertEquals(2, calcularMuestreo(4000, 3000))
        assertEquals(4, calcularMuestreo(4096, 3072))
    }

    @Test
    fun unaFotoChicaNoSeReduce() {
        assertEquals(1, calcularMuestreo(800, 600))
        assertEquals(1, calcularMuestreo(0, 0))
    }

    @Test
    fun laOrientacionDeLaCamaraSeCorrige() {
        assertEquals(90f, gradosPorOrientacion(ExifInterface.ORIENTATION_ROTATE_90), 0f)
        assertEquals(270f, gradosPorOrientacion(ExifInterface.ORIENTATION_ROTATE_270), 0f)
        assertEquals(0f, gradosPorOrientacion(ExifInterface.ORIENTATION_NORMAL), 0f)
    }
}
