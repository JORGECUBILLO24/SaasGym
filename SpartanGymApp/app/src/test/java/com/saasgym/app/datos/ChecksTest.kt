package com.saasgym.app.datos

import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.sesionDe
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Response
import java.io.IOException

/** Los checks se guardan primero en el celular, se suben después y nunca se pierden por un error. */
@RunWith(RobolectricTestRunner::class)
class ChecksTest {
    private val base = baseEnMemoria()
    private var sesion: SesionGuardada? = sesionDe("ana")
    private var hoy = "2026-12-23" // miércoles
    private var programadas = 0
    private var servidor = listOf(rutina("r1", 1, 2, 3))
    private val enviados = mutableListOf<Pair<String, CheckLocal>>()
    private var api: suspend (CheckLocal) -> Response<*> = { Response.success(Unit) }

    private fun cuentaActiva() = sesion?.let { Cuenta("gym-1", it.userId) }
    private val repo = RepositorioRutinas(base, ::cuentaActiva, { Response.success(servidor) }, { programadas++ }, { hoy })
    private val subidor = SubidorChecks(base, { sesion }, ::cuentaActiva) { token, check ->
        enviados += token to check
        api(check)
    }

    @After fun cerrar() = base.close()

    private fun prueba(bloque: suspend () -> Unit) = runBlocking { repo.actualizar(ANA); bloque() }
    private suspend fun ver(cuenta: Cuenta = ANA) = withTimeout(10_000) { repo.observar(cuenta).first() }
    private fun error(codigo: Int, cuerpo: String = "") = Response.error<Unit>(codigo, cuerpo.toResponseBody(null))
    private fun problema(http: Int, codigo: String, detalle: String) = error(http, """{"codigo":"$codigo","detail":"$detalle"}""")

    @Test
    fun elCheckSeVeAlInstanteYQuedaPorSubir() = prueba {
        repo.marcar(ANA, "r1", 2, true)
        val datos = ver()
        assertEquals(setOf(2L), datos.hechos("r1"))
        assertEquals(1.0 / 3, datos.rutinas[0].progresoSemana!!, 0.0001)
        assertEquals(1, datos.porSubir)
        assertEquals(1, programadas)
    }

    @Test
    fun elDobleToqueNoDuplica() = prueba {
        coroutineScope { List(2) { async { repo.marcar(ANA, "r1", 2, true) } }.awaitAll() }
        assertEquals(1, base.checks().de("gym-1", "ana").size)
        subidor.subir()
        assertEquals(1, enviados.size)
    }

    @Test
    fun seSubeConElDiaEnQueSeToco() = prueba {
        repo.marcar(ANA, "r1", 2, true)
        hoy = "2026-12-24"
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertEquals("2026-12-23", enviados.single().second.fecha)
        assertTrue(enviados.single().second.completado)
        assertEquals(0, ver().porSubir)
    }

    @Test
    fun loSubidoSigueMarcadoHastaQueLaRutinaLoTraiga() = prueba {
        repo.marcar(ANA, "r1", 2, true)
        subidor.subir()
        assertEquals(setOf(2L), ver().hechos("r1"))
        servidor = listOf(rutina("r1", 1, 2, 3, hechos = setOf(2)))
        repo.actualizar(ANA)
        assertEquals(setOf(2L), ver().hechos("r1"))
        assertTrue(base.checks().de("gym-1", "ana").isEmpty())
    }

    @Test
    fun unaRutinaPedidaAntesDeSubirNoDesmarcaElCheck() = prueba {
        val salio = CompletableDeferred<Unit>()
        val llego = CompletableDeferred<Unit>()
        val lento = RepositorioRutinas(base, ::cuentaActiva, {
            salio.complete(Unit); llego.await(); Response.success(listOf(rutina("r1", 1, 2, 3)))
        }, {}, { hoy })
        repo.marcar(ANA, "r1", 2, true)
        coroutineScope {
            val pedido = async { lento.actualizar(ANA) }
            salio.await()
            subidor.subir()
            llego.complete(Unit)
            pedido.await()
        }
        assertEquals(1, enviados.size)
        assertEquals(setOf(2L), ver().hechos("r1"))
    }

    @Test
    fun desmarcarTambienSeSube() = prueba {
        repo.marcar(ANA, "r1", 2, true)
        subidor.subir()
        repo.marcar(ANA, "r1", 2, false)
        assertTrue(ver().hechos("r1").isEmpty())
        subidor.subir()
        assertEquals(listOf(true, false), enviados.map { it.second.completado })
    }

    @Test
    fun desmarcarOtroDiaQuitaElCheckQueSeguiaSinSubir() = prueba {
        repo.marcar(ANA, "r1", 2, true)
        hoy = "2026-12-24"
        repo.marcar(ANA, "r1", 2, false)
        assertTrue(ver().hechos("r1").isEmpty())
        subidor.subir()
        assertTrue(enviados.none { it.second.completado })
        assertEquals(setOf("2026-12-23", "2026-12-24"), enviados.map { it.second.fecha }.toSet())
    }

    @Test
    fun elCheckDeLaSemanaPasadaSeSubePeroNoCuentaEnEsta() = prueba {
        repo.marcar(ANA, "r1", 2, true)
        hoy = "2026-12-28"
        assertTrue(ver().hechos("r1").isEmpty())
        assertEquals(1, ver().porSubir)
        subidor.subir()
        assertEquals("2026-12-23", enviados.single().second.fecha)
    }

    @Test
    fun siCambiaMientrasSeEnviaSeVuelveAEnviar() = prueba {
        repo.marcar(ANA, "r1", 2, true)
        api = { if (it.completado) repo.marcar(ANA, "r1", 2, false); Response.success(Unit) }
        subidor.subir()
        assertEquals(listOf(true, false), enviados.map { it.second.completado })
        assertEquals(0, ver().porSubir)
    }

    @Test
    fun ningunaRespuestaDeErrorBorraElPendiente() = prueba {
        val casos: List<Pair<() -> Response<Unit>, ResultadoSubida>> = listOf(
            { error(400) } to ResultadoSubida.LISTO,
            { problema(401, "NO_AUTENTICADO", "Sesión vencida") } to ResultadoSubida.LISTO,
            { problema(403, "ACCESO_DENEGADO", "No es socio") } to ResultadoSubida.LISTO,
            { problema(403, "SESION_DE_OTRO_SOCIO", "Otra cuenta") } to ResultadoSubida.LISTO,
            { problema(403, "CAMBIO_PASSWORD_REQUERIDO", "Cambia la clave") } to ResultadoSubida.LISTO,
            { error(404) } to ResultadoSubida.REINTENTAR,
            { error(409) } to ResultadoSubida.REINTENTAR,
            { error(429) } to ResultadoSubida.REINTENTAR,
            { error(500) } to ResultadoSubida.REINTENTAR,
            { error(503) } to ResultadoSubida.REINTENTAR,
            { throw IOException("sin red") } to ResultadoSubida.REINTENTAR,
            { throw IllegalStateException("respuesta ilegible") } to ResultadoSubida.REINTENTAR
        )
        casos.forEachIndexed { i, (respuesta, esperado) ->
            repo.marcar(ANA, "r1", 2, true)
            repo.reintentarDetenidos(ANA)
            enviados.clear()
            api = { respuesta() }
            assertEquals("caso $i", esperado, subidor.subir())
            assertEquals("caso $i", 1, enviados.size)
            val datos = ver()
            assertEquals("caso $i", 1, datos.porSubir + datos.detenidos)
            assertEquals("caso $i", setOf(2L), datos.hechos("r1"))
        }
    }

    @Test
    fun sinRedSeConservaTodoYSeReintenta() = prueba {
        repo.marcar(ANA, "r1", 1, true)
        repo.marcar(ANA, "r1", 2, true)
        api = { throw IOException("sin red") }
        assertEquals(ResultadoSubida.REINTENTAR, subidor.subir())
        assertEquals(1, enviados.size) // sin red no tiene sentido probar los demás
        assertEquals(2, ver().porSubir)
        api = { Response.success(Unit) }
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertEquals(0, ver().porSubir)
    }

    @Test
    fun unCheckRechazadoNoFrenaALosDemasNiInsiste() = prueba {
        repo.marcar(ANA, "r1", 1, true)
        repo.marcar(ANA, "r1", 2, true)
        api = { if (it.ejercicioId == 1L) problema(400, "REGLA_NEGOCIO", "Ese ejercicio no pertenece a esta rutina.") else Response.success(Unit) }
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        val datos = ver()
        assertEquals(0, datos.porSubir)
        assertEquals(1, datos.detenidos)
        assertEquals("Ese ejercicio no pertenece a esta rutina.", datos.motivo)
        enviados.clear()
        subidor.subir()
        assertTrue(enviados.isEmpty())

        api = { Response.success(Unit) }
        repo.reintentarDetenidos(ANA)
        subidor.subir()
        assertEquals(1, enviados.size)
        assertEquals(0, ver().detenidos)
    }

    @Test
    fun elMotivoNuncaEsUnaPaginaWebEntera() = prueba {
        repo.marcar(ANA, "r1", 1, true)
        api = { error(403, "<html><body>Forbidden</body></html>") }
        subidor.subir()
        assertEquals("El servidor no lo aceptó (código 403).", ver().motivo)
    }

    @Test
    fun elSocioPuedeDescartarSoloLoRechazado() = prueba {
        repo.marcar(ANA, "r1", 1, true)
        repo.marcar(ANA, "r1", 2, true)
        api = { if (it.ejercicioId == 1L) error(400) else throw IOException() }
        subidor.subir()
        assertEquals(1, ver().detenidos)
        repo.descartarDetenidos(ANA)
        assertEquals(0, ver().detenidos)
        assertEquals(1, ver().porSubir) // lo que solo espera red no se toca
    }

    @Test
    fun losPendientesDeAnaNoSeVenNiSeEnvianConLaSesionDeBeto() = prueba {
        repo.marcar(ANA, "r1", 2, true)
        sesion = sesionDe("beto")
        repo.actualizar(BETO)
        assertEquals(DatosSocio(servidor), ver(BETO))
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertTrue(enviados.isEmpty())

        sesion = sesionDe("ana", marca = "nueva")
        subidor.subir()
        assertEquals(sesion!!.token, enviados.single().first)
        assertEquals("ana", enviados.single().second.usuarioId)
    }

    @Test
    fun siEntraBetoAMitadDeLaSubidaLoDeAnaSeDetieneAhi() = prueba {
        val deAna = sesion!!.token
        repo.marcar(ANA, "r1", 1, true)
        repo.marcar(ANA, "r1", 2, true)
        api = { sesion = sesionDe("beto"); Response.success(Unit) }
        subidor.subir()
        assertEquals(listOf(deAna), enviados.map { it.first }) // el que ya iba en camino fue con la sesión de Ana
        // El que llegó a subir ya no hace falta en el celular; el otro sigue pendiente.
        assertEquals(listOf(CheckLocal.PENDIENTE), base.checks().de("gym-1", "ana").map { it.estado })
    }

    @Test
    fun sinSesionNoSeEnviaNadaNiSeBorra() = prueba {
        repo.marcar(ANA, "r1", 2, true)
        sesion = null
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertTrue(enviados.isEmpty())
        assertEquals(1, base.checks().de("gym-1", "ana").size)
    }

    @Test
    fun dosSubidasALaVezEnvianUnaSolaVez() = prueba {
        repo.marcar(ANA, "r1", 2, true)
        api = { delay(100); Response.success(Unit) }
        coroutineScope { List(2) { async { subidor.subir() } }.awaitAll() }
        assertEquals(1, enviados.size)
    }
}
