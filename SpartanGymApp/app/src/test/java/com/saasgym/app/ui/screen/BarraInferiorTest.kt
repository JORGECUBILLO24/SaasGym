package com.saasgym.app.ui.screen

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.network.NotificacionResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.ui.theme.SaasGymAppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** La barra de abajo: cinco espacios iguales, nada tapado ni cortado. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class BarraInferiorTest {
    @get:Rule val pantalla = createAndroidComposeRule<ComponentActivity>()
    private val app: Application = RuntimeEnvironment.getApplication()

    private fun abrir(entrenador: Boolean = false, letra: Float = 1f) = pantalla.setContent {
        CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, letra)) {
            SaasGymAppTheme {
                if (entrenador) PantallaEntrenador(usuario = "beto@ejemplo.test", appConfig = AppConfigResponse(), mensajesNoLeidos = 120)
                else PantallaUsuario(usuario = "ana@ejemplo.test", socioId = "ana", appConfig = AppConfigResponse(), mensajesNoLeidos = 3)
            }
        }
    }

    private fun conApp(prueba: () -> Unit) {
        val base = baseEnMemoria()
        prepararApp(app, base)
        try { prueba() } finally { DatosLocales.usar(null); base.close() }
    }

    private fun pestanas() = pantalla.onAllNodes(isSelectable()).let { nodos -> List(nodos.fetchSemanticsNodes().size) { nodos[it] } }

    /** El teléfono mide 360 dp y la barra flota con 14 a cada lado. */
    private val ESPACIO = (360.dp - 28.dp) / 5

    private fun comprobar(central: String) {
        val cajas = pestanas().map { it.getUnclippedBoundsInRoot() }
        assertEquals(5, cajas.size)
        cajas.forEach { assertEquals(ESPACIO.value, it.width.value, 0.6f) }
        assertEquals(180f, ((cajas[2].left + cajas[2].right) / 2).value, 0.6f)
        assertTrue(pantalla.onAllNodes(hasText(central) and isSelectable()).fetchSemanticsNodes().isNotEmpty())
        // El del centro sobresale hacia arriba, y todos terminan a la misma altura.
        cajas.forEach { assertEquals(cajas[2].bottom.value, it.bottom.value, 0.6f) }
        assertTrue(cajas[2].top < cajas[0].top - 16.dp)
        // Ninguna etiqueta se corta ni se sale de su espacio.
        for (etiqueta in pestanas().mapNotNull { it.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.last()?.text }) {
            val medidas = mutableListOf<TextLayoutResult>()
            pantalla.onAllNodes(hasText(etiqueta), useUnmergedTree = true).fetchSemanticsNodes()
                .last().config[SemanticsActions.GetTextLayoutResult].action!!(medidas)
            val texto = medidas.single()
            val ancho = texto.getLineRight(0) - texto.getLineLeft(0)
            assertEquals(1, texto.lineCount)
            assertTrue("$etiqueta mide $ancho y tiene ${texto.size.width}", ancho <= texto.size.width + 1)
            assertTrue(etiqueta, ancho <= with(pantalla.density) { ESPACIO.toPx() })
        }
    }

    @Test
    fun laDelSocioTieneCincoEspaciosIgualesConElQrAlCentro() = conApp {
        abrir()
        pantalla.esperarTexto("Inicio").assertIsSelected()
        comprobar("QR")
        assertTrue(pantalla.hay("Mensajes, 3 sin leer"))
        pantalla.esperarDescripcion("Escanear el QR para entrar").performClick()
        pantalla.esperarDescripcion("Escanear el QR para entrar").assertIsSelected()
    }

    @Test
    fun conLetraAlDobleNingunaEtiquetaSeCorta() = conApp { abrir(letra = 2f); pantalla.esperarTexto("Inicio"); comprobar("QR") }

    @Test
    fun laDelEntrenadorTieneSusOpciones() {
        abrir(entrenador = true, letra = 1.5f)
        pantalla.esperarTexto("Socios")
        comprobar("Rutinas")
        assertTrue(pantalla.hay("99+"))
    }

    /** Al bajar del todo, lo último queda por encima de la barra y de su círculo. */
    @Test
    fun loUltimoDelInicioDelSocioNoQuedaDetras() = conApp {
        abrir()
        pantalla.esperarTexto("Horario")
        bajarDelTodo()
        val barra = pestanas()[2].getUnclippedBoundsInRoot()
        val ultimo = pantalla.onNode(hasText("Horario")).getUnclippedBoundsInRoot()
        assertTrue("termina en ${ultimo.bottom} y la barra empieza en ${barra.top}", ultimo.bottom <= barra.top)
    }

    /** Lo que usan todas las pestañas del entrenador. */
    @Test
    fun unaPantallaDesplazableDejaLibreLaBarra() {
        pantalla.setContent {
            CompositionLocalProvider(LocalAltoBarra provides 110.dp) {
                Column(Modifier.fillMaxSize().desplazable()) {
                    Spacer(Modifier.height(1500.dp))
                    Text("Final")
                }
            }
        }
        bajarDelTodo()
        assertEquals(740f - 110f, pantalla.esperarTexto("Final").getUnclippedBoundsInRoot().bottom.value, 1f)
    }

    private fun bajarDelTodo() = repeat(4) { pantalla.onRoot().performTouchInput { swipeUp() } }

    @Test
    fun losAvisosSeAbrenDesdeLaCampanaDelInicio() = conApp {
        abrir()
        pantalla.esperarDescripcion("Avisos").performClick()
        pantalla.esperarTexto("Comunicados, rutinas y novedades de tu gimnasio")
        pantalla.esperarTexto("Inicio").assertIsSelected()
        pantalla.runOnUiThread { pantalla.activity.onBackPressedDispatcher.onBackPressed() }
        pantalla.esperarTexto("Vamos a entrenar")
        assertFalse(pantalla.activity.isFinishing)
    }

    @Test
    fun laCampanaDiceCuantosFaltan() {
        pantalla.setContent { SaasGymAppTheme { CampanaAvisos(contarAvisosNoLeidos(listOf(NotificacionResponse(id = "a"), NotificacionResponse(id = "b", leida = true)))) {} } }
        pantalla.esperarDescripcion("Avisos, 1 sin leer")
    }

    /** Ninguna pantalla interna del socio cierra la app con «atrás». */
    @Test
    fun atrasEnCadaPantallaDelSocioVuelveAlInicio() = conApp {
        abrir()
        fun atras() = pantalla.runOnUiThread { pantalla.activity.onBackPressedDispatcher.onBackPressed() }
        for (acceso in listOf("Mi plan", "Progreso", "Pagos", "Tienda", "Comidas", "Mi objetivo")) {
            pantalla.esperarTexto(acceso).performScrollTo().performClick()
            pantalla.waitUntil(10_000) { !pantalla.hay("Vamos a entrenar") }
            atras()
            pantalla.esperarTexto("Vamos a entrenar")
            assertFalse(acceso, pantalla.activity.isFinishing)
        }
        for (pestana in listOf("Rutina", "Perfil")) {
            pantalla.esperarTexto(pestana).performClick()
            pantalla.waitUntil(10_000) { !pantalla.hay("Vamos a entrenar") }
            atras()
            pantalla.esperarTexto("Vamos a entrenar")
        }
    }
}
