package com.saasgym.app.ui.screen

import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import com.saasgym.app.ui.theme.SaasGymAppTheme
import com.saasgym.app.ui.theme.TextoClaro
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Lo que no pone su propio color (flecha, títulos, nombres) no puede salir negro sobre el fondo negro. */
@RunWith(RobolectricTestRunner::class)
class TemaTest {
    @get:Rule val pantalla = createComposeRule()

    private fun colorDelContenido(oscuro: Boolean): Color {
        var color = Color.Unspecified
        pantalla.setContent { SaasGymAppTheme(darkTheme = oscuro) { color = LocalContentColor.current } }
        pantalla.waitForIdle()
        return color
    }

    @Test fun enOscuroElContenidoSinColorPropioEsBlanco() = assertEquals(Color.White, colorDelContenido(oscuro = true))

    @Test fun enClaroEsElColorDelTextoClaro() = assertEquals(TextoClaro, colorDelContenido(oscuro = false))
}
