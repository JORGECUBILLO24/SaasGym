package com.saasgym.app.ui.screen

import android.app.Application
import android.util.TypedValue
import android.view.ContextThemeWrapper
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.unit.dp
import com.saasgym.app.R
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.ui.theme.SaasGymAppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Lo que se ve antes de que la API responda: fondo oscuro y el logo, desde el primer cuadro. */
@RunWith(RobolectricTestRunner::class)
class ArranqueTest {
    @get:Rule val pantalla = createComposeRule()
    private val app: Application = RuntimeEnvironment.getApplication()

    private fun colorDe(atributo: Int): Int {
        val valor = TypedValue()
        ContextThemeWrapper(app, R.style.Theme_SaasGymApp).theme.resolveAttribute(atributo, valor, true)
        return valor.data
    }

    @Test
    fun laVentanaArrancaOscura() = assertEquals(0xFF0A0A0D.toInt(), colorDe(android.R.attr.windowBackground))

    @Test
    @Config(sdk = [34])
    fun laPantallaDeArranqueDeAndroid12TambienEsOscura() =
        assertEquals(0xFF0A0A0D.toInt(), colorDe(android.R.attr.windowSplashScreenBackground))

    @Test
    fun elLogoDelApkSaleEnElPrimerCuadro() {
        pantalla.mainClock.autoAdvance = false
        pantalla.setContent { SaasGymAppTheme { MarcaAplicacion(AppConfigResponse(), alturaLogo = 148.dp) } }
        pantalla.onNodeWithContentDescription("SaasGym").assertExists()
    }
}
