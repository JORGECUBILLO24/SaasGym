package com.saasgym.app.ui.screen

import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** La foto del ingreso la sirve la API: si está dormida, se vuelve a pedir hasta que responde. */
@RunWith(RobolectricTestRunner::class)
class FotoIngresoTest {
    @get:Rule val pantalla = createComposeRule()

    @Test
    fun siElServidorTardaLaFotoSaleCuandoResponde() {
        var intentos = 0
        pantalla.setContent {
            ImagenMarca(source = null, respaldo = "/foto.webp", contentDescription = "foto del ingreso", cargar = { ruta ->
                if (ruta == null || ++intentos < 3) null else Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
            })
        }

        pantalla.waitUntil(20_000) { pantalla.onAllNodesWithContentDescription("foto del ingreso").fetchSemanticsNodes().isNotEmpty() }

        assertEquals(3, intentos)
    }
}
