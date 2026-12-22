package com.saasgym.app.ui.screen

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import com.saasgym.app.ui.theme.SaasGymAppTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CierreDeSesionTest {
    @get:Rule val pantalla = createComposeRule()
    private var cerro = false
    private var cancelo = false

    private fun abrir(series: Int, checks: Int, haySesion: Boolean = true, subirTodo: suspend () -> Int = { 0 }) = pantalla.setContent {
        SaasGymAppTheme { DialogoCerrarSesion(series, checks, subirTodo, { haySesion }, onCerrar = { cerro = true }, onCancelar = { cancelo = true }) }
    }

    @Test
    fun sinPendientesSoloPideConfirmar() {
        abrir(0, 0)
        assertFalse(pantalla.hay("Subir y cerrar"))
        pantalla.esperarTexto("Cerrar sesión").performClick()
        assertTrue(cerro)
    }

    @Test
    fun conPendientesOfreceLasTresSalidas() {
        abrir(6, 0)
        pantalla.esperarTexto("Tienes 6 series sin subir", parte = true).assertIsDisplayed()
        pantalla.esperarTexto("Cancelar").performClick()
        assertTrue(cancelo)
        pantalla.esperarTexto("Cerrar igual").performClick()
        assertTrue(cerro)
    }

    @Test
    fun subirYCerrarEsperaAQueSuba() {
        val subida = CompletableDeferred<Int>()
        abrir(2, 1, subirTodo = { subida.await() })
        pantalla.esperarTexto("Subir y cerrar").performClick()
        pantalla.esperarTexto("Subiendo…")
        assertFalse(cerro)
        subida.complete(0)
        pantalla.waitUntil(5_000) { cerro }
    }

    @Test
    fun siAlgoNoSubeNoCierraYLoDice() {
        var intentos = 0
        abrir(2, 1, subirTodo = { intentos++; 3 })
        pantalla.esperarTexto("Subir y cerrar").performClick()
        pantalla.esperarTexto("No se pudo subir todo: faltan 3.", parte = true)
        assertFalse(cerro)
        pantalla.esperarTexto("Intentar de nuevo").performClick()
        pantalla.waitUntil(5_000) { intentos == 2 }
        pantalla.esperarTexto("Cerrar igual").performClick()
        assertEquals(true, cerro)
    }

    @Test
    fun siLaSesionVenceMientrasSubeSeCierraIgual() {
        abrir(2, 0, haySesion = false, subirTodo = { 2 })
        pantalla.esperarTexto("Subir y cerrar").performClick()
        pantalla.waitUntil(5_000) { cerro }
    }

    @Test
    fun cancelarMientrasSubeNoCierra() {
        abrir(2, 0, subirTodo = { CompletableDeferred<Int>().await() })
        pantalla.esperarTexto("Subir y cerrar").performClick()
        pantalla.esperarTexto("Cancelar").performClick()
        assertTrue(cancelo)
        assertFalse(cerro)
    }
}
