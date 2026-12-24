package com.saasgym.app.ui.screen

import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Los adornos se mueven al entrar y se quedan quietos: lo único en bucle es la demostración. */
@RunWith(RobolectricTestRunner::class)
class SinBuclesTest {
    @get:Rule val pantalla = createComposeRule()

    @Test
    fun elAdornoSeMueveAlEntrarYLuegoSeQuedaQuieto() {
        var valor = 0f
        pantalla.mainClock.autoAdvance = false
        pantalla.setContent { valor = vaivenAlEntrar(de = 1f, a = 1.25f, reposo = 1f, duracionMs = 400) }
        pantalla.mainClock.advanceTimeBy(300)
        assert(valor > 1f) { "No se movió: $valor" }
        pantalla.mainClock.advanceTimeBy(10_000)
        assertEquals(1f, valor, 0.0001f)
    }
}
