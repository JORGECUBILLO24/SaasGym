package com.saasgym.app.util

import android.app.Application
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import retrofit2.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/** Reintentar un pedido cuya respuesta se perdió no puede crear otro. */
@RunWith(RobolectricTestRunner::class)
class EnviosSinRepetirTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val claves = mutableListOf<String>()

    private data class Pedido(val producto: String, val cantidad: Int)

    private fun enviar(pedido: Pedido, ahora: Long = 1_000_000, responder: () -> Response<String> = { Response.success("ok") }) =
        runBlocking {
            runCatching { enviarSinRepetir(app, pedido, ahora) { clave -> claves += clave; responder() } }
        }

    private val perdida: () -> Response<String> = { throw java.io.IOException("se cortó") }

    @Test
    fun sinRespuestaElReintentoLlevaLaMismaClave() {
        enviar(Pedido("agua", 1), responder = perdida)
        enviar(Pedido("agua", 1), ahora = 1_060_000)
        assertEquals(claves[0], claves[1])
        assertEquals(true, claves[0].matches(Regex("[A-Za-z0-9_-]{8,80}")))
    }

    @Test
    fun yaRecibidoElSiguienteEsOtroPedido() {
        enviar(Pedido("agua", 1))
        enviar(Pedido("agua", 1))
        assertNotEquals(claves[0], claves[1])
    }

    @Test
    fun otroContenidoEsOtraClave() {
        enviar(Pedido("agua", 1), responder = perdida)
        enviar(Pedido("agua", 2))
        assertNotEquals(claves[0], claves[1])
    }

    @Test
    fun unErrorDelServidorConservaLaClave() {
        // Un 502 puede llegar con el pedido ya guardado.
        enviar(Pedido("agua", 1)) { Response.error(502, "".toResponseBody()) }
        enviar(Pedido("agua", 1))
        assertEquals(claves[0], claves[1])
    }

    @Test
    fun pasadaUnaHoraEsUnPedidoNuevo() {
        enviar(Pedido("agua", 1), responder = perdida)
        enviar(Pedido("agua", 1), ahora = 1_000_000 + 3_600_001)
        assertNotEquals(claves[0], claves[1])
    }
}
