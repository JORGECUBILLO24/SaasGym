package com.saasgym.app.ui.screen

import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performTextReplacement
import com.saasgym.app.network.ConversacionResponse
import com.saasgym.app.network.EnviarMensajeRequest
import com.saasgym.app.network.MarcarLeidosRequest
import com.saasgym.app.network.MensajeConversacionResponse
import com.saasgym.app.network.NoLeidosResponse
import com.saasgym.app.ui.theme.SaasGymAppTheme
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import retrofit2.Response
import java.io.IOException
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.resumeWithException

/** El chat visto por el socio: ningún mensaje se salta ni queda leído sin haberse mostrado. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class MensajeriaScreenTest {
    @get:Rule val pantalla = createComposeRule()

    private val servidor = mutableListOf<MensajeConversacionResponse>()
    private val pedidosDesde = mutableListOf<String?>()
    private val marcados = mutableListOf<String>()
    private var alAbrir: Response<ConversacionResponse> = Response.success(ConversacionResponse("c1", entrenadorNombre = "Beto Entrenador"))

    private var enPausa = false
    private var pausado: Continuation<Any?>? = null

    @Suppress("UNCHECKED_CAST")
    private val api = apiFalsa { metodo, args ->
        when (metodo) {
            "abrirConversacion" -> alAbrir
            "listarMensajes" -> {
                val desde = args[1] as String?
                pedidosDesde += desde
                Response.success(servidor.filter { desde == null || it.enviadoEn!! > desde || (it.autorRol == ENTRENADOR && it.id !in marcados) })
            }
            "enviarMensaje" -> if (enPausa) { pausado = args.last() as Continuation<Any?>; COROUTINE_SUSPENDED } else mensaje("mio", SOCIO, 30, (args[1] as EnviarMensajeRequest).texto).also { servidor += it }.let { Response.success(it) }
            "marcarMensajesLeidos" -> { marcados += (args[1] as MarcarLeidosRequest).mensajeIds; Response.success(Unit) }
            "contarMensajesNoLeidos" -> Response.success(NoLeidosResponse(servidor.count { it.autorRol == ENTRENADOR && it.id !in marcados }.toLong()))
            else -> error("No se esperaba $metodo")
        }
    }

    private fun mensaje(id: String, rol: String, segundo: Int, texto: String = "texto $id") =
        MensajeConversacionResponse(id, autorRol = rol, texto = texto, enviadoEn = "2026-11-03T16:%02d:%02dZ".format(segundo / 60, segundo % 60))

    private fun abrirChat() {
        pantalla.setContent { SaasGymAppTheme { MensajeriaScreen(esEntrenador = false, onVolver = {}, api = api) } }
        pantalla.esperarTexto("Beto Entrenador").performClick()
    }

    private fun pasarDiezSegundos() {
        pantalla.mainClock.advanceTimeBy(10_500)
        pantalla.waitForIdle()
    }

    @Test
    fun loNuevoSePideDesdeElUltimoAjenoYNoDesdeElPropio() {
        servidor += mensaje("ajeno1", ENTRENADOR, 10)
        abrirChat()
        pantalla.esperarTexto("texto ajeno1")

        pantalla.onNode(hasSetTextAction()).performTextReplacement("ya voy")
        pantalla.onNodeWithContentDescription("Enviar").performClick()
        pantalla.esperarTexto("ya voy")
        // El entrenador escribió antes que el socio, pero su mensaje llegó después.
        servidor += mensaje("ajeno2", ENTRENADOR, 20)
        pedidosDesde.clear()
        pasarDiezSegundos()

        assertEquals(servidor.first { it.id == "ajeno1" }.enviadoEn, pedidosDesde.first())
        pantalla.esperarTexto("texto ajeno2")
        pantalla.waitUntil(5_000) { "ajeno2" in marcados }
    }

    @Test
    fun soloSeMarcanLosQueSeVieronEnPantalla() {
        repeat(80) { servidor += mensaje("m$it", ENTRENADOR, it) }
        abrirChat()
        // Abre por el primero sin leer, no por el último.
        pantalla.esperarTexto("texto m0")
        pantalla.waitUntil(5_000) { "m0" in marcados }
        pasarDiezSegundos()
        assertFalse("m79" in marcados)

        pantalla.onNode(hasScrollToIndexAction()).performScrollToIndex(79)
        pantalla.waitUntil(5_000) { "m79" in marcados }
        assertFalse("m40" in marcados)
    }

    @Test
    fun unoQueApenasAsomaNoCuentaComoVisto() {
        repeat(40) { servidor += mensaje("m$it", ENTRENADOR, it, "texto m$it " + "largo ".repeat(it % 7 * 9)) }
        abrirChat()
        pantalla.waitUntil(5_000) { marcados.isNotEmpty() }
        val fondo = pantalla.onNode(hasScrollToIndexAction()).getUnclippedBoundsInRoot().bottom
        for (indice in listOf(7, 12, 18, 25, 33)) {
            pantalla.onNode(hasScrollToIndexAction()).performScrollToIndex(indice)
            pantalla.waitForIdle()
            val ultimo = marcados.maxOf { it.removePrefix("m").toInt() }
            val bajo = pantalla.onNodeWithText("texto m$ultimo ", substring = true).getUnclippedBoundsInRoot().bottom
            assertTrue("m$ultimo termina en $bajo y la lista en $fondo", bajo <= fondo)
        }
    }

    @Test
    fun siSeVuelveMientrasEnviaYFallaElTextoNoSePierde() {
        servidor += mensaje("ajeno", ENTRENADOR, 1)
        enPausa = true
        abrirChat()
        pantalla.esperarTexto("texto ajeno")
        pantalla.onNode(hasSetTextAction()).performTextReplacement("ya voy")
        pantalla.onNodeWithContentDescription("Enviar").performClick()
        pantalla.waitUntil(5_000) { pausado != null }
        pantalla.onNodeWithContentDescription("Volver").performClick()
        pantalla.esperarTexto("Beto Entrenador")
        pantalla.runOnIdle { pausado!!.resumeWithException(IOException("sin red")) }

        pantalla.esperarTexto("Beto Entrenador").performClick()
        pantalla.esperarTexto("ya voy")
    }

    /** El teclado le quita la mitad del alto a la pantalla. */
    @Test
    fun conElTecladoAbiertoSeVenElEncabezadoElUltimoMensajeYElCampo() {
        repeat(30) { servidor += mensaje("m$it", ENTRENADOR, it).copy(leidoEn = "2026-11-03T17:00:00Z") }
        var alto by mutableStateOf(700.dp)
        pantalla.setContent {
            Box(Modifier.height(alto)) { SaasGymAppTheme { MensajeriaScreen(esEntrenador = false, onVolver = {}, api = api) } }
        }
        pantalla.esperarTexto("Beto Entrenador").performClick()
        pantalla.esperarTexto("texto m29").assertIsDisplayed()
        alto = 320.dp
        pantalla.waitForIdle()
        pantalla.onNodeWithText("Conversación").assertIsDisplayed()
        pantalla.onNodeWithText("texto m29").assertIsDisplayed()
        pantalla.onNode(hasSetTextAction()).assertIsDisplayed()
        val campo = pantalla.onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        assertTrue(campo.bottom <= 320.dp)
        assertTrue(pantalla.onNodeWithText("texto m29").getUnclippedBoundsInRoot().bottom <= campo.top)
    }

    @Test
    fun atrasVuelveALaListaYDespuesSaleDelChat() {
        servidor += mensaje("ajeno", ENTRENADOR, 1)
        var salio = false
        lateinit var atras: OnBackPressedDispatcher
        pantalla.setContent {
            atras = LocalOnBackPressedDispatcherOwner.current!!.onBackPressedDispatcher
            SaasGymAppTheme { MensajeriaScreen(esEntrenador = false, onVolver = { salio = true }, api = api) }
        }
        pantalla.esperarTexto("Beto Entrenador").performClick()
        pantalla.esperarTexto("texto ajeno")
        pantalla.runOnUiThread { atras.onBackPressed() }
        pantalla.esperarTexto("Beto Entrenador")
        assertFalse(salio)
        pantalla.runOnUiThread { atras.onBackPressed() }
        pantalla.runOnIdle { assertTrue(salio) }
    }

    @Test
    fun losPropiosNoSeMarcan() {
        servidor += mensaje("propio", SOCIO, 1)
        servidor += mensaje("ajeno", ENTRENADOR, 2)
        abrirChat()
        pantalla.waitUntil(5_000) { marcados.isNotEmpty() }
        assertEquals(listOf("ajeno"), marcados)
    }

    @Test
    fun sinEntrenadorSeVeElMensajeYNoElJson() {
        alAbrir = Response.error(400, """{"type":"about:blank","status":400,"detail":"Tu gimnasio aún no te asigna entrenador","codigo":"REGLA"}""".toResponseBody(null))
        pantalla.setContent { SaasGymAppTheme { MensajeriaScreen(esEntrenador = false, onVolver = {}, api = api) } }
        pantalla.esperarTexto("Tu gimnasio aún no te asigna entrenador")
        assertFalse(pantalla.hay("{"))
    }

    @Test
    fun siLaRespuestaNoTraeMotivoTampocoSeVeElJson() {
        alAbrir = Response.error(400, """{"status":400}""".toResponseBody(null))
        pantalla.setContent { SaasGymAppTheme { MensajeriaScreen(esEntrenador = false, onVolver = {}, api = api) } }
        pantalla.esperarTexto("No se pudo abrir la conversación")
        assertTrue(!pantalla.hay("{"))
    }

    private fun abrirConBarra() = pantalla.setContent {
        SaasGymAppTheme { MensajeriaScreen(esEntrenador = false, onVolver = {}, api = api, barra = { androidx.compose.material3.Text("BARRA") }) }
    }

    @Test
    fun laBarraSeVeEnLaListaYSoloSeOcultaEnElChat() {
        servidor += mensaje("ajeno", ENTRENADOR, 1)
        abrirConBarra()
        pantalla.esperarTexto("Beto Entrenador")
        assertTrue(pantalla.hay("BARRA"))
        pantalla.esperarTexto("Beto Entrenador").performClick()
        pantalla.esperarTexto("texto ajeno")
        assertFalse(pantalla.hay("BARRA"))
    }

    @Test
    fun sinEntrenadorEsUnEstadoVacioYSigueLaBarra() {
        alAbrir = Response.error(400, """{"status":400,"detail":"Tu gimnasio aún no te asigna entrenador","codigo":"REGLA_NEGOCIO"}""".toResponseBody(null))
        abrirConBarra()
        pantalla.esperarTexto("Todavía no puedes escribir")
        assertTrue(pantalla.hay("Tu gimnasio aún no te asigna entrenador"))
        assertTrue(pantalla.hay("BARRA"))
    }

    private companion object {
        const val SOCIO = "ROLE_SOCIO"
        const val ENTRENADOR = "ROLE_ENTRENADOR"
    }
}
