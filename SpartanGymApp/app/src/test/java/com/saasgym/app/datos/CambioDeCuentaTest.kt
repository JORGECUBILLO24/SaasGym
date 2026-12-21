package com.saasgym.app.datos

import android.app.Application
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.network.SessionStore
import com.saasgym.app.sesionDe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import retrofit2.Response

/** Qué queda en el celular al cerrar sesión, al entrar otra cuenta y al vencer la sesión (opción B). */
@RunWith(RobolectricTestRunner::class)
class CambioDeCuentaTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()
    private lateinit var datos: DatosLocales

    /** Escribe como lo haría la pantalla, sin pasar por la API. */
    private val rutinas = RepositorioRutinas(base, { SessionStore.ultimaCuenta(app) }, {
        Response.success(listOf<RutinaResumenResponse>(rutina("r-$it", 1, 2, 3)))
    })

    @Before
    fun preparar() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        RetrofitClient.init(app)
        datos = DatosLocales(app, base)
        DatosLocales.usar(datos)
    }

    @After
    fun cerrar() { DatosLocales.usar(null); base.close() }

    /** Ana con su rutina, un check ya subido y otro pendiente. */
    private suspend fun anaEntrena() {
        datos.entrar(sesionDe("ana"))
        rutinas.actualizar(ANA)
        base.checks().guardar(CheckLocal("gym-1", "ana", "r-ana", 1, "2026-12-23", true, estado = CheckLocal.SUBIDO))
        base.checks().guardar(CheckLocal("gym-1", "ana", "r-ana", 2, "2026-12-23", true))
        base.checks().guardar(CheckLocal("gym-1", "ana", "r-ana", 3, "2026-12-23", true, estado = CheckLocal.DETENIDO))
    }

    private suspend fun checksDeAna() = base.checks().de("gym-1", "ana").map { it.ejercicioId }
    private suspend fun rutinasDeAna() = base.rutinas().de("gym-1", "ana").size
    private fun subidasProgramadas() = WorkManager.getInstance(app).getWorkInfosForUniqueWork(SubidaPendientes.NOMBRE).get().count { !it.state.isFinished }

    @Test
    fun cerrarSesionBorraTodoMenosLoPendiente() = runBlocking {
        anaEntrena()
        datos.cerrarSesion().join()
        assertEquals(0, rutinasDeAna())
        assertEquals(listOf(2L, 3L), checksDeAna())
        assertNull(SessionStore.ultimaCuenta(app))
        assertNull(SessionStore.cargar(app))
        assertEquals(0, subidasProgramadas())
    }

    @Test
    fun entrarOtraCuentaBorraLoDeLaAnteriorMenosLoPendiente() = runBlocking {
        anaEntrena()
        SessionStore.vencer(app, SessionStore.cargar(app)!!.token) // no cerró sesión: se le venció
        datos.entrar(sesionDe("beto"))
        assertEquals(0, rutinasDeAna())
        assertEquals(listOf(2L, 3L), checksDeAna())
        assertEquals(DatosSocio(), rutinas.observar(BETO).first())
        assertEquals(0, subidasProgramadas()) // Beto no sube lo de Ana
    }

    @Test
    fun entrarUnEntrenadorTambienBorraLoDelSocio() = runBlocking {
        anaEntrena()
        datos.entrar(sesionDe("profe", rol = "ROLE_ENTRENADOR"))
        assertEquals(0, rutinasDeAna())
        assertEquals(listOf(2L, 3L), checksDeAna())
        assertEquals("ROLE_ENTRENADOR", SessionStore.cargar(app)?.role)
    }

    @Test
    fun alVolverSuDuenaLoPendienteReapareceYSeSube() = runBlocking {
        anaEntrena()
        datos.cerrarSesion().join()
        datos.entrar(sesionDe("beto"))
        datos.cerrarSesion().join()
        datos.entrar(sesionDe("ana", marca = "nueva"))
        assertEquals(2, rutinas.observar(ANA).first().porSubir)
        assertEquals(1, subidasProgramadas())
    }

    @Test
    fun laSesionVencidaNoBorraNada() = runBlocking {
        anaEntrena()
        SessionStore.vencer(app, SessionStore.cargar(app)!!.token)
        datos.alAbrir().join()
        assertEquals(1, rutinasDeAna())
        assertEquals(listOf(1L, 2L, 3L), checksDeAna())
        assertEquals(ANA, SessionStore.ultimaCuenta(app))
        // Y al volver a entrar la misma cuenta, todo sigue ahí.
        datos.entrar(sesionDe("ana", marca = "nueva"))
        assertEquals(1, rutinasDeAna())
        assertEquals(listOf(1L, 2L, 3L), checksDeAna())
    }

    @Test
    fun siElCelularSeApagoAlCerrarSesionSeTerminaDeBorrarAlAbrir() = runBlocking {
        anaEntrena()
        SessionStore.limpiar(app)
        datos.alAbrir().join()
        assertEquals(0, rutinasDeAna())
        assertEquals(listOf(2L, 3L), checksDeAna())
    }

    @Test
    fun alAbrirConSesionSeProgramaLoPendiente() = runBlocking {
        anaEntrena()
        WorkManager.getInstance(app).cancelAllWork().result.get()
        datos.alAbrir().join()
        assertEquals(1, subidasProgramadas())
    }

    @Test
    fun elArranqueDelProcesoNoReiniciaLaEsperaDeUnaSubidaProgramada() = runBlocking {
        anaEntrena()
        SubidaPendientes.programar(app)
        fun activa() = WorkManager.getInstance(app).getWorkInfosForUniqueWork(SubidaPendientes.NOMBRE).get().single { !it.state.isFinished }.id
        val antes = activa()
        datos.alAbrir().join() // Android abrió la app solo para correr ese trabajo
        assertEquals(antes, activa())
        datos.alMostrar().join() // el socio volvió a la app: se prueba enseguida
        assertNotEquals(antes, activa())
    }

    @Test
    fun loRechazadoSeVuelveAIntentarCuandoVuelveSuDuena() = runBlocking {
        anaEntrena()
        datos.cerrarSesion().join()
        datos.entrar(sesionDe("ana", marca = "nueva"))
        val visto = rutinas.observar(ANA).first()
        assertEquals(2, visto.porSubir)
        assertEquals(0, visto.detenidos)
    }

    @Test
    fun siLaBaseFallaIgualSePuedeEntrar() = runBlocking {
        base.openHelper.writableDatabase.execSQL("DROP TABLE checks_locales")
        datos.entrar(sesionDe("profe", rol = "ROLE_ENTRENADOR"))
        assertEquals("profe", SessionStore.cargar(app)?.userId)
        datos.cerrarSesion().join()
        assertNull(SessionStore.cargar(app))
    }
}
