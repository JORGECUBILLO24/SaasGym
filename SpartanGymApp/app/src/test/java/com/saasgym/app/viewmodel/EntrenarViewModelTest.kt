package com.saasgym.app.viewmodel

import android.app.Application
import android.os.Looper
import androidx.work.testing.WorkManagerTestInitHelper
import com.saasgym.app.datos.ANA
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.RutinaGuardada
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.datos.rutinaConSeries
import com.saasgym.app.entrenamiento.Marca
import com.saasgym.app.entrenamiento.Propuesta
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SaasGymApi
import com.saasgym.app.network.SessionStore
import com.saasgym.app.sesionDe
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.IOException
import java.lang.reflect.Proxy

/** Lo que pasa al tocar los botones de la pantalla de entrenamiento. */
@RunWith(RobolectricTestRunner::class)
class EntrenarViewModelTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()
    private val sinRed = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SaasGymApi::class.java)) { _, _, _ -> throw IOException("sin red") } as SaasGymApi
    private val datosLocales = DatosLocales(app, base) { sinRed }
    private var reloj = 10_000L
    private val vm by lazy { EntrenarViewModel(app, datosLocales) { reloj } }
    private val pantalla = CoroutineScope(Dispatchers.Main + Job())

    @Before
    fun preparar() = runBlocking {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        RetrofitClient.init(app)
        DatosLocales.usar(datosLocales)
        SessionStore.guardar(app, sesionDe("ana"))
        val json = Gson().toJson(rutinaConSeries("r1", 25L to 3, 30L to 2))
        base.rutinas().guardar(listOf(RutinaGuardada("gym-1", "ana", "r1", 0, "2026-12-21", json)))
        pantalla.launch { vm.observar(ANA, "r1") }
        esperar { vm.datos != null }
    }

    @After
    fun cerrar() { pantalla.cancel(); DatosLocales.usar(null); base.close() }

    private fun esperar(condicion: () -> Boolean) {
        val limite = System.currentTimeMillis() + 10_000
        while (true) {
            shadowOf(Looper.getMainLooper()).idle()
            if (condicion()) return
            check(System.currentTimeMillis() < limite) { "No pasó a tiempo" }
            Thread.sleep(5)
        }
    }

    private fun series() = vm.datos!!.series
    private fun fila() = vm.vista(25)!!.actual!!.numero

    @Test
    fun guardarPasaALaSiguienteFila() {
        vm.guardar(25, fila(), Marca(4000, 10))
        esperar { series().size == 1 && vm.deshacer != null }
        assertEquals(2, fila())
        assertEquals(Propuesta(4000, 10), vm.vista(25)!!.actual!!.propuesta)
        assertEquals("Serie 1 guardada", vm.deshacer!!.texto)
    }

    @Test
    fun elDobleToqueGuardaUnaSolaSerieAunqueLaPantallaYaHayaPasadoALaSiguiente() {
        vm.guardar(25, 1, Marca(4000, 10))
        vm.guardar(25, 1, Marca(4000, 10))
        esperar { series().size == 1 }
        reloj += 400
        vm.guardar(25, fila(), Marca(4000, 10)) // el dedo rebotó sobre la fila 2
        shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(200); shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, runBlocking { base.series().de("gym-1", "ana").size })
        reloj += 1_000
        vm.guardar(25, fila(), Marca(4000, 10))
        esperar { series().size == 2 }
    }

    @Test
    fun deshacerDevuelveLosValoresALaFilaYSePuedeVolverAGuardar() {
        vm.guardar(25, 1, Marca(4100, 7))
        esperar { series().size == 1 && vm.deshacer != null }
        vm.deshacer()
        esperar { series().isEmpty() }
        assertNull(vm.deshacer)
        assertEquals(Propuesta(4100, 7), vm.vista(25)!!.actual!!.propuesta)
        reloj += 2_000
        vm.guardar(25, 1, Marca(4100, 8))
        esperar { series().size == 1 }
        assertEquals(Marca(4100, 8), series().single().marca)
    }

    @Test
    fun borrarTambienSePuedeDeshacer() {
        vm.guardar(25, 1, Marca(4000, 10))
        esperar { series().size == 1 && vm.deshacer != null }
        vm.borrar(series().single(), numero = 1)
        esperar { series().isEmpty() && vm.deshacer?.texto == "Serie 1 borrada" }
        vm.deshacer()
        esperar { series().size == 1 }
    }

    @Test
    fun loQueSeCambiaEnUnaFilaSeConservaAlIrAOtroEjercicio() {
        vm.cambiar(25, 1, Propuesta(5000, 4))
        vm.cambiar(30, 1, Propuesta(2000, 15))
        assertEquals(Propuesta(5000, 4), vm.vista(25)!!.actual!!.propuesta)
        assertEquals(Propuesta(2000, 15), vm.vista(30)!!.actual!!.propuesta)
    }

    @Test
    fun agregarSerieSumaUnaFilaSoloEnEstaSesion() {
        vm.agregarSerie(25)
        assertEquals(4, vm.vista(25)!!.filas.size)
        assertEquals(3, vm.datos!!.plan!!.ejercicios!!.first().series)
        vm.terminar {}
        esperar { vm.vista(25)!!.filas.size == 3 }
    }

    @Test
    fun conLaSesionVencidaSeSigueAnotando() {
        SessionStore.vencer(app, SessionStore.cargar(app)!!.token)
        vm.guardar(25, 1, Marca(4000, 10))
        esperar { series().size == 1 }
        assertFalse(vm.falloAlGuardar)
    }

    @Test
    fun siNoSePudoGuardarSeAvisaYNoSePierdeLoEscrito() {
        vm.cambiar(25, 1, Propuesta(5000, 4))
        SessionStore.limpiar(app) // otra cosa cerró la sesión: ya no es la cuenta activa
        vm.guardar(25, 1, Marca(5000, 4))
        esperar { vm.falloAlGuardar }
        assertEquals(Propuesta(5000, 4), vm.vista(25)!!.actual!!.propuesta)
        assertTrue(series().isEmpty())
    }
}
