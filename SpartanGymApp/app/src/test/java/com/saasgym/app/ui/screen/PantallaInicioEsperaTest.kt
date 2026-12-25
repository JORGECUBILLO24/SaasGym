package com.saasgym.app.ui.screen

import android.app.Application
import android.os.Looper
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.work.testing.WorkManagerTestInitHelper
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.ui.theme.SaasGymAppTheme
import com.saasgym.app.viewmodel.LoginViewModel
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** Mientras el servidor despierta se ve cuánto va y se puede cancelar. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class PantallaInicioEsperaTest {
    @get:Rule val pantalla = createComposeRule()
    private val app: Application = RuntimeEnvironment.getApplication()

    @Before
    fun preparar() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        RetrofitClient.init(app)
    }

    private fun abrir(config: AppConfigResponse = AppConfigResponse()) {
        val dormido = apiFalsa { metodo, _ -> if (metodo == "salud") throw RuntimeException("dormido") else error("No se esperaba $metodo") }
        val login = LoginViewModel(app, dormido) { true }
        pantalla.setContent { SaasGymAppTheme { PantallaInicio(config, onLoginSuccess = { _, _, _ -> }, loginViewModel = login) } }
    }

    private fun campo(indice: Int) = pantalla.onAllNodes(hasSetTextAction())[indice]

    private fun pasan(segundos: Long) {
        pantalla.mainClock.advanceTimeBy(segundos * 1000)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(segundos))
        pantalla.waitForIdle()
    }

    @Test
    fun seVeElTiempoYSePuedeCancelar() {
        abrir()
        campo(0).performTextReplacement("mi-gimnasio")
        campo(1).performTextReplacement("ana@ejemplo.test")
        campo(2).performTextReplacement("x")
        pantalla.onNode(hasText("Iniciar sesión") and hasClickAction()).performScrollTo().performClick()

        pasan(65)
        assertTrue(pantalla.hay("1:0"))
        pantalla.onNodeWithText("Cancelar").performScrollTo().performClick()
        pasan(2)

        assertFalse(pantalla.hay("1:0"))
        assertFalse(pantalla.hay("Cancelar"))
    }

    @Test
    fun laAppDeUnGimnasioNoPreguntaElCodigo() {
        RetrofitClient.init(app, "gimnasio-ejemplo")
        try {
            abrir(AppConfigResponse(gymName = "Gimnasio Ejemplo"))
            assertFalse(pantalla.hay("Código del gimnasio"))
            assertTrue(pantalla.hay("Bienvenido a Gimnasio Ejemplo"))
            org.junit.Assert.assertEquals("gimnasio-ejemplo", RetrofitClient.gimnasioActual())
        } finally {
            RetrofitClient.init(app, "")
        }
    }

    @Test
    fun conElCodigoVacioNoSaleLaMarcaDeNingunGimnasio() {
        abrir(AppConfigResponse(gymName = "Spartan Gym", appName = "Spartan Gym"))

        campo(0).performTextReplacement("")

        assertTrue(pantalla.hay("Bienvenido a SaasGym"))
        assertFalse(pantalla.hay("Spartan Gym"))
    }
}
