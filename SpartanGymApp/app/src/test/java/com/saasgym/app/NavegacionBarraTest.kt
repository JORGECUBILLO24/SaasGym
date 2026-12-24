package com.saasgym.app

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.network.SessionStore
import com.saasgym.app.ui.screen.esperarTexto
import com.saasgym.app.ui.screen.hay
import com.saasgym.app.ui.screen.prepararApp
import com.saasgym.app.ui.theme.SaasGymAppTheme
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** En Mensajes la barra sigue: se cambia de pestaña desde ahí y «atrás» vuelve a la anterior. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class NavegacionBarraTest {
    @get:Rule val pantalla = createAndroidComposeRule<ComponentActivity>()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()

    @Before fun preparar() { prepararApp(app, base) }

    @After fun cerrar() { DatosLocales.usar(null); base.close() }

    private fun abrir() = pantalla.setContent { SaasGymAppTheme { SaasGymNavigation(sesionGuardada = SessionStore.cargar(app)) } }

    private fun tocar(pestana: String) {
        pantalla.waitUntil(10_000) { pantalla.onAllNodes(hasText(pestana) and isSelectable()).fetchSemanticsNodes().isNotEmpty() }
        pantalla.onNode(hasText(pestana) and isSelectable()).performClick()
    }

    @Test
    fun desdeMensajesSeCambiaDePestana() {
        abrir()
        tocar("Mensajes")
        tocar("Rutina")
        pantalla.esperarTexto("Mis rutinas")
    }

    @Test
    fun atrasDesdeLaListaDeMensajesVuelveALaPestanaDeAntes() {
        abrir()
        tocar("Rutina")
        pantalla.esperarTexto("Mis rutinas")
        tocar("Mensajes")
        pantalla.waitUntil(10_000) { !pantalla.hay("Mis rutinas") }
        pantalla.runOnUiThread { pantalla.activity.onBackPressedDispatcher.onBackPressed() }
        pantalla.esperarTexto("Mis rutinas")
    }
}
