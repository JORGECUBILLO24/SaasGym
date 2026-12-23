package com.saasgym.app.ui.screen

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Una rutina asignada con la app abierta no aparecía hasta cerrarla y abrirla de nuevo. */
@RunWith(RobolectricTestRunner::class)
class RefrescoSocioTest {
    @get:Rule val pantalla = createComposeRule()

    private class Dueno : LifecycleOwner {
        override val lifecycle = LifecycleRegistry.createUnsafe(this)
    }

    private val dueno = Dueno()
    private var seccion by mutableIntStateOf(0)
    private var cargado by mutableStateOf(true)
    private var pedidos = 0

    private fun estado(nuevo: Lifecycle.State) {
        pantalla.runOnUiThread { dueno.lifecycle.currentState = nuevo }
        pantalla.waitForIdle()
    }

    private fun mostrar() {
        pantalla.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides dueno) { RefrescarRutinaYPlan(seccion, cargado) { pedidos++ } }
        }
        estado(Lifecycle.State.RESUMED)
    }

    @Test
    fun alVolverALaAppSePideDeNuevo() {
        cargado = false
        mostrar()
        assertEquals("la primera carga la hace la pantalla", 0, pedidos)
        cargado = true
        pantalla.waitForIdle()
        estado(Lifecycle.State.CREATED)
        estado(Lifecycle.State.RESUMED)
        assertEquals(1, pedidos)
    }

    @Test
    fun alEntrarEnRutinaOInicioTambienYEnLasDemasNo() {
        mostrar()
        val antes = pedidos
        seccion = 1
        pantalla.waitForIdle()
        assertEquals(antes + 1, pedidos)
        seccion = 5
        pantalla.waitForIdle()
        estado(Lifecycle.State.CREATED)
        estado(Lifecycle.State.RESUMED)
        assertEquals(antes + 1, pedidos)
        seccion = 0
        pantalla.waitForIdle()
        assertEquals(antes + 2, pedidos)
    }
}
