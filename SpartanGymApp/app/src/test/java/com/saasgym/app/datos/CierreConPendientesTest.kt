package com.saasgym.app.datos

import android.app.Application
import androidx.work.testing.WorkManagerTestInitHelper
import com.saasgym.app.network.ResultadoSerie
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SaasGymApi
import com.saasgym.app.network.SessionStore
import com.saasgym.app.network.SincronizarRequest
import com.saasgym.app.network.SincronizarResponse
import com.saasgym.app.sesionDe
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import retrofit2.Response
import java.lang.reflect.Proxy

/** «Subir y cerrar»: solo se cierra cuando ya no queda nada, o cuando el socio lo decide. */
@RunWith(RobolectricTestRunner::class)
class CierreConPendientesTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()
    private val pedidos = mutableListOf<String>()
    private var responder: (SincronizarRequest) -> Response<*> = { envio ->
        Response.success(SincronizarResponse(emptyList(), envio.sesiones.flatMap { s -> s.series.map { ResultadoSerie(it.id, "GUARDADA") } }))
    }
    private val api = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SaasGymApi::class.java)) { _, metodo, args ->
        pedidos += metodo.name
        if (metodo.name == "sincronizarSeries") responder(args[0] as SincronizarRequest) else Response.success("".toResponseBody(null))
    } as SaasGymApi
    private val datos = DatosLocales(app, base) { api }

    @Before
    fun preparar() = runBlocking {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        RetrofitClient.init(app)
        DatosLocales.usar(datos)
        datos.entrar(sesionDe("ana"))
        val ahora = System.currentTimeMillis()
        base.series().guardar(SesionLocal("x1", "gym-1", "ana", "r1", ahora))
        base.series().guardar(SerieLocal("s1", "gym-1", "ana", "x1", 1, 1, 4000, 10, ahora))
        base.series().guardar(SerieLocal("s2", "gym-1", "ana", "x1", 1, 2, 4000, 10, ahora, estado = SerieLocal.DETENIDA))
        base.checks().guardar(CheckLocal("gym-1", "ana", "r1", 2, "2026-12-21", true))
    }

    @After
    fun cerrar() { DatosLocales.usar(null); base.close() }

    @Test
    fun subeTodoInclusoLoQueEstabaRechazado() = runBlocking {
        assertEquals(0, datos.subirTodo())
        assertEquals(listOf("sincronizarSeries", "marcarEjercicioCompletado"), pedidos)
        assertTrue(base.series().de("gym-1", "ana").all { it.estado == SerieLocal.SUBIDA })
        assertFalse(datos.cerrando)
    }

    @Test
    fun siNoSePudoDiceCuantoQuedaYNoCierra() = runBlocking {
        responder = { Response.error<Unit>(503, "".toResponseBody(null)) }
        assertEquals(2, datos.subirTodo()) // el check sí subió
        assertEquals("ana", SessionStore.cargar(app)?.userId)
        assertEquals(2, base.series().de("gym-1", "ana").size)
    }

    @Test
    fun mientrasSubeSeSabeQueSeEstaCerrando() = runBlocking {
        var visto = false
        responder = { visto = datos.cerrando; Response.error<Unit>(401, "".toResponseBody(null)) }
        datos.subirTodo()
        assertTrue(visto) // si la sesión vence justo aquí, la navegación termina de cerrar
        assertFalse(datos.cerrando)
    }
}
