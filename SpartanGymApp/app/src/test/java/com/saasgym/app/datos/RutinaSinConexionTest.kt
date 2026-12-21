package com.saasgym.app.datos

import com.saasgym.app.network.RutinaResumenResponse
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Response
import java.io.IOException

/** La rutina se guarda en el celular y se muestra sin esperar a la API. */
@RunWith(RobolectricTestRunner::class)
class RutinaSinConexionTest {
    private val base = baseEnMemoria()
    private var activa: Cuenta? = ANA
    private var hoy = "2026-12-23" // miércoles
    private var responder: suspend (String) -> Response<List<RutinaResumenResponse>> = { throw IOException("sin red") }
    private val repo = RepositorioRutinas(base, { activa }, { responder(it) }, hoy = { hoy })

    @After fun cerrar() = base.close()

    private fun ver(cuenta: Cuenta) = runBlocking { withTimeout(10_000) { repo.observar(cuenta).first() } }

    @Test
    fun laRutinaGuardadaSeMuestraSinRed() = runBlocking {
        responder = { Response.success(listOf(rutina("r2", 7), rutina("r1", 1, 2, hechos = setOf(1)))) }
        repo.actualizar(ANA)
        responder = { throw IOException("sin red") }
        try { repo.actualizar(ANA); fail("Debía fallar la red") } catch (_: IOException) {}

        val datos = ver(ANA)
        assertEquals(listOf("r2", "r1"), datos.rutinas.map { it.id })
        assertEquals("Ejercicio 2", datos.rutinas[1].ejercicios!![1].ejercicio)
        assertEquals(setOf(1L), datos.hechos("r1"))
    }

    @Test
    fun unErrorDeLaApiNoBorraLaRutinaGuardada() = runBlocking {
        responder = { Response.success(listOf(rutina("r1", 1))) }
        repo.actualizar(ANA)
        responder = { Response.error(500, "".toResponseBody(null)) }
        assertEquals(500, repo.actualizar(ANA).code())
        assertEquals(listOf("r1"), ver(ANA).rutinas.map { it.id })
    }

    @Test
    fun siLaApiYaNoTraeUnaRutinaDesaparece() = runBlocking {
        responder = { Response.success(listOf(rutina("r1", 1), rutina("r2", 2))) }
        repo.actualizar(ANA)
        responder = { Response.success(listOf(rutina("r2", 2))) }
        repo.actualizar(ANA)
        assertEquals(listOf("r2"), ver(ANA).rutinas.map { it.id })
    }

    @Test
    fun cadaCuentaVeSoloLoSuyo() = runBlocking {
        responder = { Response.success(listOf(rutina("de-$it", 1))) }
        repo.actualizar(ANA)
        activa = BETO
        repo.actualizar(BETO)
        val otroGimnasio = Cuenta("gym-2", "ana")
        assertEquals(listOf("de-ana"), ver(ANA).rutinas.map { it.id })
        assertEquals(listOf("de-beto"), ver(BETO).rutinas.map { it.id })
        assertTrue(ver(otroGimnasio).rutinas.isEmpty())
    }

    @Test
    fun unaRespuestaQueLlegaDespuesDeSalirNoSeGuarda() = runBlocking {
        val llego = CompletableDeferred<Unit>()
        responder = { llego.await(); Response.success(listOf(rutina("r1", 1))) }
        val pedido = async { repo.actualizar(ANA) }
        yield()
        activa = null // cerró sesión mientras la API respondía
        llego.complete(Unit)
        pedido.await()
        assertTrue(ver(ANA).rutinas.isEmpty())
    }

    @Test
    fun loCompletadoSeReiniciaElLunesAunqueNoHayaRed() = runBlocking {
        responder = { Response.success(listOf(rutina("r1", 1, 2, hechos = setOf(1)))) }
        repo.actualizar(ANA)
        hoy = "2026-12-27" // domingo: misma semana
        assertEquals(setOf(1L), ver(ANA).hechos("r1"))
        hoy = "2026-12-28" // lunes
        val datos = ver(ANA)
        assertTrue(datos.hechos("r1").isEmpty())
        assertEquals(0.0, datos.rutinas[0].progresoSemana!!, 0.0)
    }

    @Test
    fun unaPortadaEnormeNoImpideAbrirLaRutina() = runBlocking {
        // Android no puede leer una fila de más de 2 MB: la rutina se guarda sin la portada.
        val enorme = "data:image/jpeg;base64," + "A".repeat(3_000_000)
        responder = { Response.success(listOf(rutina("r1", 1).copy(imagenUrl = enorme))) }
        repo.actualizar(ANA)
        assertEquals(listOf("r1"), ver(ANA).rutinas.map { it.id })
    }
}
