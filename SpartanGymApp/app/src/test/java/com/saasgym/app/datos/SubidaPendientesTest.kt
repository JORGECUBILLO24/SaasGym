package com.saasgym.app.datos

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.saasgym.app.network.SessionStore
import com.saasgym.app.sesionDe
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class SubidaPendientesTest {
    private val app: Context = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()

    @Before
    fun preparar() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        DatosLocales.usar(DatosLocales(app, base))
    }

    @After
    fun cerrar() { DatosLocales.usar(null); base.close() }

    private fun trabajos() = WorkManager.getInstance(app).getWorkInfosForUniqueWork(SubidaPendientes.NOMBRE).get()

    @Test
    fun marcarVariosChecksProgramaUnaSolaSubidaQueEsperaRed() = runBlocking {
        SessionStore.guardar(app, sesionDe("ana"))
        val repo = DatosLocales.de(app).repositorio
        repo.marcar(ANA, "r1", 1, true)
        repo.marcar(ANA, "r1", 2, true)
        val activos = trabajos().filterNot { it.state.isFinished }
        assertEquals(1, activos.size)
        assertEquals(WorkInfo.State.ENQUEUED, activos[0].state)
        assertEquals(NetworkType.CONNECTED, activos[0].constraints.requiredNetworkType)
    }

    @Test
    fun noSeCortaUnaSubidaQueYaEstaCorriendo() {
        assertEquals(ExistingWorkPolicy.APPEND_OR_REPLACE, SubidaPendientes.politica(corriendo = true, enseguida = true))
        assertEquals(ExistingWorkPolicy.REPLACE, SubidaPendientes.politica(corriendo = false, enseguida = true))
        assertEquals(ExistingWorkPolicy.KEEP, SubidaPendientes.politica(corriendo = true, enseguida = false))
        assertEquals(ExistingWorkPolicy.KEEP, SubidaPendientes.politica(corriendo = false, enseguida = false))
    }

    @Test
    fun elEstadoDelTrabajoDiceSiCorreOSiYaFallo() {
        assertEquals(TrabajoSubida(), resumir(emptyList()))
        assertEquals(TrabajoSubida(), resumir(listOf(WorkInfo.State.ENQUEUED to 0))) // espera red o unos segundos
        assertEquals(TrabajoSubida(corriendo = true), resumir(listOf(WorkInfo.State.RUNNING to 1, WorkInfo.State.BLOCKED to 0)))
        assertEquals(TrabajoSubida(fallo = true), resumir(listOf(WorkInfo.State.ENQUEUED to 2)))
        assertEquals(TrabajoSubida(), resumir(listOf(WorkInfo.State.SUCCEEDED to 3)))
    }

    @Test
    fun sinSesionLaSubidaTerminaYLoPendienteSigueGuardado() = runBlocking {
        base.checks().guardar(CheckLocal("gym-1", "ana", "r1", 1, "2026-12-23", true))
        val resultado = TestListenableWorkerBuilder<SubidaPendientes>(app).build().doWork()
        assertEquals(ListenableWorker.Result.success(), resultado)
        assertEquals(1, base.checks().de("gym-1", "ana").size)
    }

    @Test
    fun siLaBaseFallaSeReintentaEnVezDeCerrarLaApp() = runBlocking {
        SessionStore.guardar(app, sesionDe("ana"))
        base.openHelper.writableDatabase.execSQL("DROP TABLE checks_locales")
        val resultado = TestListenableWorkerBuilder<SubidaPendientes>(app).build().doWork()
        assertEquals(ListenableWorker.Result.retry(), resultado)
        assertTrue(trabajos().isEmpty())
    }
}
