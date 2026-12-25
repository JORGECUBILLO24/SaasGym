package com.saasgym.app.datos

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import androidx.work.ListenableWorker
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.saasgym.app.network.NotificacionResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SessionStore
import com.saasgym.app.sesionDe
import com.saasgym.app.ui.screen.apiFalsa
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import retrofit2.Response
import java.io.IOException

/** Los avisos del gimnasio salen en la barra del celular una sola vez, y solo a su dueño. */
@RunWith(RobolectricTestRunner::class)
class AvisosCelularTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val barra = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private var avisos: List<NotificacionResponse>? = emptyList()

    @Before
    fun preparar() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        RetrofitClient.init(app)
        RetrofitClient.sustituir(apiFalsa { metodo, _ ->
            if (metodo != "obtenerNotificaciones") error("No se esperaba $metodo")
            Response.success(avisos ?: throw IOException("sin red"))
        })
        SessionStore.guardar(app, sesionDe("ana"))
    }

    @After
    fun cerrar() { AvisosCelular.cancelar(app); RetrofitClient.sustituir(null); SessionStore.limpiar(app) }

    private fun aviso(id: String, leida: Boolean = false) = NotificacionResponse(id, "Pago", "Aviso $id", "Mensaje $id", leida, "2026-12-25T10:00:00")
    private fun revisar() = runBlocking { TestListenableWorkerBuilder<AvisosCelular>(app).build().doWork() }
    private fun enLaBarra() = shadowOf(barra).allNotifications.map { shadowOf(it).contentTitle.toString() }

    @Test
    fun laPrimeraVezNoSueltaLosViejosYDespuesSoloLosNuevos() {
        avisos = listOf(aviso("1"))
        revisar()
        assertEquals(emptyList<String>(), enLaBarra())

        avisos = listOf(aviso("3"), aviso("2", leida = true), aviso("1"))
        revisar()
        assertEquals(listOf("Aviso 3"), enLaBarra())

        barra.cancelAll()
        revisar()
        assertEquals(emptyList<String>(), enLaBarra())
    }

    @Test
    fun elPermisoSePideUnaSolaVez() {
        assertEquals(false, AvisosCelular.tocaPedirPermiso(app))
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(true, AvisosCelular.tocaPedirPermiso(app))
        assertEquals(false, AvisosCelular.tocaPedirPermiso(app))
    }

    @Test
    fun muchosDeUnaVezNoLlenanLaBarra() {
        revisar()
        avisos = (1..9).map { aviso("$it") }
        revisar()
        assertEquals(AvisosCelular.MAXIMO, enLaBarra().size)
    }

    @Test
    fun sinRedNoOlvidaLoVisto() {
        avisos = listOf(aviso("1"))
        revisar()
        avisos = null
        assertEquals(ListenableWorker.Result.success(), revisar())
        avisos = listOf(aviso("2"), aviso("1"))
        revisar()
        assertEquals(listOf("Aviso 2"), enLaBarra())
    }

    @Test
    fun alCambiarDeCuentaEmpiezaDeCeroYSinSesionNoHaceNada() {
        revisar()
        SessionStore.guardar(app, sesionDe("beto"))
        avisos = listOf(aviso("de-beto"))
        revisar()
        assertEquals(emptyList<String>(), enLaBarra())

        SessionStore.limpiar(app)
        avisos = listOf(aviso("otro"), aviso("de-beto"))
        revisar()
        assertEquals(emptyList<String>(), enLaBarra())
    }

    @Test
    fun cerrarSesionQuitaLosAvisosYDejaDeRevisar() {
        revisar()
        avisos = listOf(aviso("1"))
        revisar()
        AvisosCelular.programar(app)
        val trabajos = { WorkManager.getInstance(app).getWorkInfosForUniqueWork(AvisosCelular.NOMBRE).get().count { !it.state.isFinished } }
        assertEquals(1, trabajos())
        AvisosCelular.cancelar(app)
        assertEquals(0, trabajos())
        assertTrue(enLaBarra().isEmpty())
    }
}
