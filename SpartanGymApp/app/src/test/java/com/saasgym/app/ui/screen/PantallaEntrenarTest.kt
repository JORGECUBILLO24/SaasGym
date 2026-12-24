package com.saasgym.app.ui.screen

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.saasgym.app.datos.ANA
import com.saasgym.app.datos.CheckLocal
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.entrenamiento.Marca
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.network.SessionStore
import com.saasgym.app.ui.theme.SaasGymAppTheme
import com.saasgym.app.viewmodel.EntrenarViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class PantallaEntrenarTest {
    @get:Rule val pantalla = createComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()
    private lateinit var datosLocales: DatosLocales
    private var reloj = 1_000_000L
    private var salio = false

    @Before fun preparar() { datosLocales = prepararApp(app, base) }

    @After fun cerrar() { DatosLocales.usar(null); base.close() }

    private fun abrir(unidad: Unidad? = Unidad.KG, letra: Float = 1f) {
        if (unidad != null) runBlocking { datosLocales.registro.elegirUnidad(ANA, unidad) }
        val vm = EntrenarViewModel(app, datosLocales) { reloj }
        pantalla.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, letra)) {
                SaasGymAppTheme { PantallaEntrenar(ANA, "r1", onSalir = { salio = true }, vm = vm, reloj = { reloj }) }
            }
        }
        pantalla.esperarTexto("Press de banca con barra")
    }

    private fun guardadas() = runBlocking { base.series().de("gym-1", "ana") }

    private fun guardarSerie(numero: Int) {
        reloj += 2_000
        pantalla.esperarTexto("GUARDAR SERIE $numero").performClick()
        pantalla.esperarTexto("Serie $numero guardada")
    }

    @Test
    fun laPrimeraVezPreguntaLaUnidadYNoVuelveAPreguntar() {
        abrir(unidad = null)
        pantalla.esperarTexto("¿Usas kilos o libras?")
        pantalla.esperarTexto("Libras (lb)").performClick()
        pantalla.waitUntil(10_000) { !pantalla.hay("¿Usas kilos o libras?") }
        pantalla.esperarDescripcion("Subir peso, 88.2 libras").assertIsDisplayed()
        assertEquals("LB", runBlocking { base.resumen().unidad("gym-1", "ana") })
    }

    @Test
    fun guardarPasaALaSiguienteAnunciaYEmpiezaElDescanso() {
        abrir()
        guardarSerie(1)
        pantalla.esperarTexto("GUARDAR SERIE 2").assertIsDisplayed()
        pantalla.esperarTexto("Descanso 1:30").assertIsDisplayed()
        assertTrue(pantalla.hay("Serie 1 guardada, 40 kilos por 10"))
        assertEquals(Marca(4000, 10), guardadas().single().marca)
    }

    @Test
    fun elDescansoAvisaAlTerminarYSePuedeSaltar() {
        abrir()
        guardarSerie(1)
        pantalla.esperarDescripcion("Sumar 15 segundos al descanso").performClick()
        pantalla.esperarTexto("Descanso 1:45")
        reloj += 105_000
        pantalla.esperarTexto("Descanso terminado").assertIsDisplayed()
        assertTrue(pantalla.hay("Terminó el descanso"))
        guardarSerie(2)
        pantalla.esperarTexto("Saltar").performClick()
        pantalla.waitUntil(10_000) { !pantalla.hay("Descanso 1:") }
    }

    @Test
    fun losBotonesCambianElValorYMantenerRepite() {
        abrir()
        pantalla.esperarDescripcion("Subir peso, 40 kilos").assertHeightIsAtLeast(64.dp).performClick()
        pantalla.esperarDescripcion("Bajar peso, 42.5 kilos").performClick()
        pantalla.esperarDescripcion("Subir repeticiones, 10")
            .performTouchInput { down(center); advanceEventTime(2_000); up() }
        pantalla.waitForIdle()
        assertFalse(pantalla.hay("Subir repeticiones, 10")) // pasó de 11
        assertFalse(pantalla.hay("Subir repeticiones, 11"))
        pantalla.esperarDescripcion("Subir peso, 40 kilos").assertIsDisplayed()
    }

    // En otro tamaño: con el de la clase, cualquier campo de texto en un diálogo (también uno de Material
    // solo) deja a Robolectric esperando sin fin.
    @Test
    @Config(qualifiers = "w320dp-h470dp-mdpi")
    fun tocarElNumeroAbreElTeclado() {
        abrir()
        pantalla.esperarDescripcion("Peso, 40 kilos. Tocar para escribirlo").performScrollTo().performClick()
        val campo = pantalla.onNode(hasSetTextAction())
        campo.performTextReplacement("9999")
        pantalla.esperarTexto("Listo").assertIsNotEnabled()
        campo.performTextReplacement("41,25")
        pantalla.esperarTexto("Listo").assertIsEnabled().performClick()
        pantalla.esperarDescripcion("Subir peso, 41.25 kilos")
    }

    @Test
    fun conMancuernasLoDiceYSinPesoNoDejaGuardar() {
        abrir()
        pantalla.esperarDescripcion("Ejercicio siguiente: Curl con mancuerna").performClick()
        pantalla.esperarDescripcion("Peso de una mancuerna, sin definir. Tocar para escribirlo").assertIsDisplayed()
        pantalla.esperarTexto("Pon el peso para guardar").assertIsNotEnabled()
    }

    @Test
    fun unaSerieGuardadaSeCorrigeYSeBorra() {
        abrir()
        guardarSerie(1)
        val fila = "Serie 1, 40 kilos por 10, guardada"
        pantalla.esperarDescripcion(fila).performScrollTo().performClick()
        pantalla.esperarTexto("Corregir la serie 1")
        pantalla.esperarDescripcion("Subir repeticiones de la serie 1, 10").performClick()
        pantalla.esperarTexto("Guardar cambios").performClick()
        pantalla.waitUntil(10_000) { guardadas().single().repeticiones == 11 }
        pantalla.esperarDescripcion("Serie 1, 40 kilos por 11, guardada").performScrollTo().performClick()
        pantalla.esperarTexto("Borrar serie").performClick()
        pantalla.waitUntil(10_000) { guardadas().single().eliminada }
        pantalla.esperarTexto("Serie 1 borrada")
        pantalla.esperarTexto("Deshacer").performClick()
        pantalla.waitUntil(10_000) { !guardadas().single().eliminada }
    }

    @Test
    fun deshacerQuitaLaSerieYElDescanso() {
        abrir()
        guardarSerie(1)
        pantalla.esperarTexto("Deshacer").performClick()
        pantalla.esperarTexto("GUARDAR SERIE 1").assertIsDisplayed()
        pantalla.waitUntil(10_000) { !pantalla.hay("Descanso 1:") }
    }

    @Test
    fun elCardioSoloLlevaCheck() {
        abrir()
        pantalla.esperarTexto("1 de 3 · Ver todos", parte = true).performClick()
        pantalla.esperarTexto("Caminadora").performClick()
        pantalla.esperarTexto("20:00")
        pantalla.esperarTexto("Marcar como hecho").performClick()
        pantalla.esperarTexto("Completado · tocar para desmarcar")
        assertTrue(runBlocking { base.checks().de("gym-1", "ana") }.single().completado)
    }

    @Test
    fun conLaSesionVencidaAvisaYSigueAnotando() {
        SessionStore.vencer(app, SessionStore.cargar(app)!!.token)
        abrir()
        pantalla.esperarTexto("Tu sesión venció. Tus series quedan en este celular; inicia sesión al terminar.").assertIsDisplayed()
        guardarSerie(1)
        assertEquals(1, guardadas().size)
        assertFalse(salio)
    }

    @Test
    fun terminarPideConfirmarYSale() {
        abrir()
        guardarSerie(1)
        pantalla.esperarDescripcion("Más opciones").performClick()
        pantalla.esperarTexto("Terminar antes").performClick()
        pantalla.esperarTexto("¿Terminar el entrenamiento?")
        pantalla.esperarTexto("Sí, terminar").performClick()

        pantalla.esperarTexto("Entrenamiento terminado")
        assertTrue(pantalla.hay("1 serie"))
        assertTrue(pantalla.hay("400 kg"))
        assertFalse(salio)
        pantalla.esperarTexto("Listo").performScrollTo().performClick()
        pantalla.waitUntil(10_000) { pantalla.waitForIdle(); salio }
    }

    private fun hechosEstaSemana(vararg ejercicios: Long) = runBlocking {
        ejercicios.forEach { base.checks().guardar(CheckLocal("gym-1", "ana", "r1", it, hoyIso(), true)) }
    }

    @Test
    fun conTodoCompletoSoloQuedaElBotonGrande() {
        hechosEstaSemana(30, 40)
        abrir()
        guardarSerie(1)
        pantalla.esperarDescripcion("Más opciones").performClick()
        pantalla.esperarTexto("Terminar antes").performClick()
        pantalla.esperarTexto("Seguir entrenando").performClick()
        guardarSerie(2)
        guardarSerie(3)

        pantalla.esperarTexto("Terminar entrenamiento").assertIsDisplayed()
        assertFalse(pantalla.hay("Más opciones"))
    }

    @Test
    fun laBarraDelDiaAvanzaConCadaEjercicio() {
        hechosEstaSemana(40)
        abrir()
        pantalla.esperarDescripcion("1 de 3 ejercicios completados").assertIsDisplayed()
    }

    @Test
    fun deslizandoSePasaDeEjercicio() {
        abrir()
        pantalla.onNodeWithTag("ejercicios").performTouchInput { swipeLeft() }
        pantalla.esperarDescripcion("Peso de una mancuerna, sin definir. Tocar para escribirlo")
        pantalla.onNodeWithTag("ejercicios").performTouchInput { swipeRight() }
        pantalla.esperarDescripcion("Peso, 40 kilos. Tocar para escribirlo")
    }

    @Test
    fun laMiniaturaAbreLaDemostracion() {
        abrir()
        assertFalse(pantalla.hay("Ver cómo se hace con texto"))
        pantalla.esperarDescripcion("Ver cómo se hace: Press de banca con barra").performClick()
        pantalla.esperarTexto("Sin animación", parte = false)
    }

    @Test
    fun kilosOLibrasSeEligeEnUnSelector() {
        abrir()
        pantalla.esperarDescripcion("Libras").performScrollTo().performClick()
        pantalla.esperarDescripcion("Subir peso, 88.2 libras")
        pantalla.waitUntil(10_000) { runBlocking { base.resumen().unidad("gym-1", "ana") } == "LB" }
        pantalla.esperarDescripcion("Libras").assertIsSelected()
    }

    @Test
    fun elAvisoDeSerieGuardadaNoTapaAgregarSerie() {
        abrir()
        guardarSerie(1)
        val agregar = pantalla.esperarTexto("+ Agregar serie").performScrollTo().getUnclippedBoundsInRoot()
        val aviso = pantalla.esperarTexto("Deshacer").getUnclippedBoundsInRoot()
        assertTrue("$agregar tapado por $aviso", agregar.bottom <= aviso.top)
    }

    @Test
    fun elDescansoEsUnaBarraQueBaja() {
        abrir()
        guardarSerie(1)
        pantalla.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(1f, 0f..1f))).assertIsDisplayed()
        reloj += 45_000
        pantalla.esperarTexto("Descanso 0:45")
        pantalla.waitForIdle()
        pantalla.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(0.5f, 0f..1f))).assertIsDisplayed()
    }

    @Test
    fun conLetraAlDobleTodoSePuedeTocar() {
        abrir(letra = 2f)
        pantalla.esperarTexto("GUARDAR SERIE 1").assertIsDisplayed()
        pantalla.esperarDescripcion("Subir peso, 40 kilos").performScrollTo().assertIsDisplayed().performClick()
        pantalla.esperarDescripcion("Bajar repeticiones, 10").performScrollTo().assertIsDisplayed()
        guardarSerie(1)
        pantalla.mainClock.advanceTimeBy(6_000) // «Deshacer» deja su lugar al descanso
        pantalla.esperarTexto("Saltar").assertIsDisplayed()
        assertEquals(Marca(4250, 10), guardadas().single().marca)
    }

    @Test
    fun siLaRutinaYaNoEstaLoDice() {
        val vm = EntrenarViewModel(app, datosLocales) { reloj }
        pantalla.setContent { SaasGymAppTheme { PantallaEntrenar(ANA, "otra", onSalir = { salio = true }, vm = vm) } }
        pantalla.esperarTexto("Esta rutina ya no está en tu celular")
        pantalla.esperarTexto("← Volver").performClick()
        assertTrue(salio)
    }
}
