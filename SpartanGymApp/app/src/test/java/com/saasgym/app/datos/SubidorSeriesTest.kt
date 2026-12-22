package com.saasgym.app.datos

import com.google.gson.Gson
import com.saasgym.app.entrenamiento.Marca
import com.saasgym.app.network.ResumenEntrenamientosResponse
import com.saasgym.app.network.ResultadoSerie
import com.saasgym.app.network.SerieDeLaApi
import com.saasgym.app.network.SerieEnviada
import com.saasgym.app.network.SesionConfirmada
import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.network.SincronizarRequest
import com.saasgym.app.network.SincronizarResponse
import com.saasgym.app.sesionDe
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Response
import java.io.IOException
import java.math.BigDecimal

/** Las series suben después, repetir no duplica y ninguna respuesta las pierde. */
@RunWith(RobolectricTestRunner::class)
class SubidorSeriesTest {
    private val base = baseEnMemoria()
    private var sesion: SesionGuardada? = sesionDe("ana")
    private var ahora = instante("2026-12-21", 19)
    private val plan = rutinaConSeries("r1", 25L to 3, 30L to 1)
    private val envios = mutableListOf<Pair<String, SincronizarRequest>>()
    private val orden = mutableListOf<String>()
    private var api: suspend (SincronizarRequest) -> Response<SincronizarResponse> = { aceptar(it) }
    private var apiChecks: suspend (CheckLocal) -> Response<*> = { Response.success(Unit) }

    private fun cuentaActiva() = sesion?.let { Cuenta("gym-1", it.userId) }
    private val registro = RegistroSeries(base, ::cuentaActiva, { sesion }, { Response.success(ResumenEntrenamientosResponse()) }, { _, _, _ -> Response.success(emptyList()) }, {}, { ahora })
    private val rutinas = RepositorioRutinas(base, ::cuentaActiva, { Response.success(listOf(plan)) }, hoy = { diaDe(ahora) })
    private val series = SubidorSeries(base, { sesion }, ::cuentaActiva, { ahora }) { token, envio ->
        envios += token to envio
        orden += "series"
        api(envio)
    }
    private val checks = SubidorChecks(base, { sesion }, ::cuentaActiva, { diaDe(ahora) }) { _, check ->
        orden += "check ${check.ejercicioId}"
        apiChecks(check)
    }
    private val subidor = SubidorPendientes(series, checks)

    @After fun cerrar() = base.close()

    private suspend fun anotar(vararg ids: String, ejercicio: Long = 25) = ids.forEach {
        ahora += 60_000
        assertTrue(registro.guardar(ANA, it, plan, ejercicio, Marca(4000, 10)))
    }
    private suspend fun todas(usuario: String = "ana") = base.series().de("gym-1", usuario)
    private suspend fun fila(id: String) = todas().first { it.id == id }
    private suspend fun estados() = todas().map { it.estado }
    private fun SincronizarRequest.enviadas(): List<SerieEnviada> = sesiones.flatMap { it.series }
    private fun resultado(envio: SincronizarRequest, serie: (SerieEnviada) -> ResultadoSerie) = Response.success(
        SincronizarResponse(envio.sesiones.map { SesionConfirmada(it.id, "2026-12-21") }, envio.enviadas().map(serie))
    )
    private fun aceptar(envio: SincronizarRequest) = resultado(envio) { ResultadoSerie(it.id, "GUARDADA") }
    private fun error(http: Int, codigo: String = "X", detalle: String = "Motivo") =
        Response.error<SincronizarResponse>(http, """{"codigo":"$codigo","detail":"$detalle"}""".toResponseBody(null))

    @Test
    fun elEnvioTieneLaFormaQueEsperaLaApi() = runBlocking {
        ahora = 1_766_365_080_000 - 60_000 // 2025-12-22T00:58:00Z
        anotar("s1")
        ahora += 5_000
        subidor.subir()
        val (token, envio) = envios.single()
        assertEquals(sesion!!.token, token)
        val json = Gson().toJson(envio)
        val idSesion = base.series().sesionesDe("gym-1", "ana").single().id
        assertEquals(
            """{"socioId":"ana","enviadoEn":"2025-12-22T00:58:05.000Z","sesiones":[{"id":"$idSesion","rutinaId":"r1",""" +
                """"iniciadaEn":"2025-12-22T00:58:00.000Z","series":[{"id":"s1","ejercicioId":25,"numero":1,"pesoKg":40.00,""" +
                """"repeticiones":10,"realizadaEn":"2025-12-22T00:58:00.000Z","revision":1,"eliminada":false}]}]}""",
            json
        )
    }

    @Test
    fun loSubidoQuedaEnElCelularYNoSeVuelveAEnviar() = runBlocking {
        anotar("s1", "s2")
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertEquals(listOf(SerieLocal.SUBIDA, SerieLocal.SUBIDA), estados())
        assertEquals("2026-12-21", base.series().sesionesDe("gym-1", "ana").single().fecha)
        subidor.subir()
        assertEquals(1, envios.size)
    }

    @Test
    fun siSeCortaLaRespuestaElReintentoLlevaLosMismosIds() = runBlocking {
        anotar("s1")
        api = { throw IOException("se cortó") }
        assertEquals(ResultadoSubida.REINTENTAR, subidor.subir())
        api = { envio -> resultado(envio) { ResultadoSerie(it.id, "YA_ESTABA") } }
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertEquals(envios[0].second.sesiones, envios[1].second.sesiones)
        assertEquals(listOf(SerieLocal.SUBIDA), estados())
    }

    @Test
    fun seEnvianHastaDoscientasPorVez() = runBlocking {
        val inicio = ahora
        base.series().guardar(SesionLocal("x", "gym-1", "ana", "r1", inicio))
        repeat(450) { base.series().guardar(SerieLocal("s$it", "gym-1", "ana", "x", 25L, 1, 4000, 10, inicio + it)) }
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertEquals(listOf(200, 200, 50), envios.map { it.second.enviadas().size })
        assertTrue(estados().all { it == SerieLocal.SUBIDA })
    }

    @Test
    fun ningunErrorDelEnvioBorraLoPendiente() = runBlocking {
        val casos: List<Triple<String, () -> Response<SincronizarResponse>, Pair<ResultadoSubida, String>>> = listOf(
            Triple("400", { error(400, "REGLA_NEGOCIO") }, ResultadoSubida.LISTO to SerieLocal.DETENIDA),
            Triple("401", { error(401, "NO_AUTENTICADO") }, ResultadoSubida.LISTO to SerieLocal.PENDIENTE),
            Triple("403 no es socio", { error(403, "ACCESO_DENEGADO") }, ResultadoSubida.LISTO to SerieLocal.DETENIDA),
            Triple("403 otra cuenta", { error(403, "SESION_DE_OTRO_SOCIO") }, ResultadoSubida.LISTO to SerieLocal.PENDIENTE),
            Triple("403 clave temporal", { error(403, "CAMBIO_PASSWORD_REQUERIDO") }, ResultadoSubida.LISTO to SerieLocal.PENDIENTE),
            Triple("404", { error(404) }, ResultadoSubida.REINTENTAR to SerieLocal.PENDIENTE),
            Triple("409", { error(409) }, ResultadoSubida.REINTENTAR to SerieLocal.PENDIENTE),
            Triple("429", { error(429) }, ResultadoSubida.REINTENTAR to SerieLocal.PENDIENTE),
            Triple("500", { error(500) }, ResultadoSubida.REINTENTAR to SerieLocal.PENDIENTE),
            Triple("sin red", { throw IOException() }, ResultadoSubida.REINTENTAR to SerieLocal.PENDIENTE),
            Triple("ilegible", { throw IllegalStateException() }, ResultadoSubida.REINTENTAR to SerieLocal.PENDIENTE),
            Triple("200 vacío", { Response.success(null) }, ResultadoSubida.REINTENTAR to SerieLocal.PENDIENTE),
            Triple("200 sin la serie", { Response.success(SincronizarResponse(emptyList(), emptyList())) }, ResultadoSubida.REINTENTAR to SerieLocal.PENDIENTE),
            Triple("estado desconocido", { Response.success(SincronizarResponse(null, listOf(ResultadoSerie("s1", "OTRO")))) }, ResultadoSubida.REINTENTAR to SerieLocal.PENDIENTE)
        )
        anotar("s1")
        for ((nombre, respuesta, esperado) in casos) {
            rutinas.reintentarDetenidos(ANA)
            envios.clear()
            api = { respuesta() }
            assertEquals(nombre, esperado.first, subidor.subir())
            assertEquals(nombre, 1, envios.size)
            assertEquals(nombre, listOf(esperado.second), estados())
            assertEquals(nombre, Marca(4000, 10), fila("s1").marca)
        }
    }

    @Test
    fun unaSerieMalaNoFrenaALasDemas() = runBlocking {
        anotar("s1", "s2", "s3")
        api = { envio -> resultado(envio) { if (it.id == "s2") ResultadoSerie(it.id, "RECHAZADA", "VALIDACION", "Ese ejercicio no existe.") else ResultadoSerie(it.id, "GUARDADA") } }
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertEquals(listOf(SerieLocal.SUBIDA, SerieLocal.DETENIDA, SerieLocal.SUBIDA), estados())
        assertEquals("Ese ejercicio no existe.", fila("s2").motivo)
        subidor.subir()
        assertEquals(1, envios.size) // no insiste sola
        // Borrarla no puede dejar un borrado que la API tampoco acepta.
        registro.borrar(ANA, "s2")
        subidor.subir()
        assertEquals(listOf("s1", "s3"), todas().map { it.id })
    }

    @Test
    fun siSeCambioEnOtroCelularQuedaLaDelServidorConAviso() = runBlocking {
        anotar("s1", "s2")
        subidor.subir()
        registro.corregir(ANA, "s1", Marca(6000, 5))
        registro.corregir(ANA, "s2", Marca(6000, 5))
        api = { envio -> resultado(envio) {
            ResultadoSerie(it.id, "DESACTUALIZADA", serie = SerieDeLaApi(it.id, it.numero, BigDecimal("42.5"), 8, 4, eliminada = it.id == "s2"))
        } }
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        val s1 = fila("s1")
        assertEquals(Marca(4250, 8), s1.marca)
        assertEquals(4 to SerieLocal.SUBIDA, s1.revision to s1.estado)
        assertEquals("Esta serie se cambió en otro celular.", s1.motivo)
        assertTrue(fila("s2").eliminada)
        assertEquals("Esta serie se borró en otro celular.", fila("s2").motivo)
        registro.corregir(ANA, "s1", Marca(5000, 5)) // si quiere, la corrige de nuevo
        assertEquals(5, fila("s1").revision)
        assertNull(fila("s1").motivo)
    }

    @Test
    fun loCorregidoMientrasSeEnviabaSeVuelveAEnviar() = runBlocking {
        anotar("s1")
        api = { envio ->
            if (envios.size == 1) registro.corregir(ANA, "s1", Marca(4500, 9))
            aceptar(envio)
        }
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertEquals(listOf(1, 2), envios.map { it.second.enviadas().single().revision })
        assertEquals(Marca(4500, 9), fila("s1").marca)
        assertEquals(SerieLocal.SUBIDA, fila("s1").estado)
    }

    // ─── ID_NO_DISPONIBLE ───

    private fun ocupado(envio: SincronizarRequest, sesiones: Set<String>, series: Set<String>) = Response.success(SincronizarResponse(
        envio.sesiones.filter { it.id !in sesiones }.map { SesionConfirmada(it.id, "2026-12-21") },
        envio.sesiones.flatMap { s -> s.series.map {
            if (s.id in sesiones || it.id in series) ResultadoSerie(it.id, "RECHAZADA", "ID_NO_DISPONIBLE", "Genera otro.") else ResultadoSerie(it.id, "GUARDADA")
        } }
    ))

    @Test
    fun siElIdDeLaSesionNoSirveSeGeneraOtroParaEllaYSusSeries() = runBlocking {
        anotar("s1", "s2")
        val vieja = base.series().sesionesDe("gym-1", "ana").single()
        api = { ocupado(it, setOf(vieja.id), emptySet()) }
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        val nueva = base.series().sesionesDe("gym-1", "ana").single()
        assertNotEquals(vieja.id, nueva.id)
        assertEquals(vieja.copy(id = nueva.id, fecha = "2026-12-21"), nueva)
        assertTrue(todas().all { it.sesionId == nueva.id && it.estado == SerieLocal.SUBIDA && it.id !in setOf("s1", "s2") && it.revision == 1 })
        assertEquals(2, todas().size)
        assertEquals(2, envios.size)
    }

    @Test
    fun siSoloEstaOcupadoElIdDeUnaSerieLaSesionNoSeParteEnDos() = runBlocking {
        anotar("s1", "s2")
        api = { ocupado(it, emptySet(), setOf("s2")) }
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertEquals(1, base.series().sesionesDe("gym-1", "ana").size)
        assertEquals(2, todas().size)
        assertTrue(todas().none { it.id == "s2" } && todas().all { it.estado == SerieLocal.SUBIDA })
    }

    @Test
    fun siNingunIdSirveNoSeQuedaIntentandoSinFin() = runBlocking {
        anotar("s1")
        api = { envio -> ocupado(envio, envio.sesiones.map { it.id }.toSet(), emptySet()) }
        assertEquals(ResultadoSubida.REINTENTAR, subidor.subir())
        assertTrue(envios.size <= 5)
        assertEquals(listOf(SerieLocal.PENDIENTE), estados())
    }

    // ─── Con los checks ───

    @Test
    fun primeroSubenLasSeriesYDespuesLosChecks() = runBlocking {
        rutinas.actualizar(ANA)
        anotar("s1", "s2", "s3")
        rutinas.marcar(ANA, "r1", 25, false)
        rutinas.marcar(ANA, "r1", 77, true)
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertEquals(listOf("series", "check 25", "check 77"), orden)
    }

    @Test
    fun siLasSeriesNoSubieronEsperaSoloElCheckDeEseEjercicio() = runBlocking {
        anotar("s1", "s2", "s3")
        rutinas.marcar(ANA, "r1", 25, false) // subirlo antes: la API lo volvería a marcar con las series
        rutinas.marcar(ANA, "r1", 77, true)
        api = { error(500) }
        assertEquals(ResultadoSubida.REINTENTAR, subidor.subir())
        assertEquals(listOf("series", "check 77"), orden)
        assertEquals(1, base.checks().de("gym-1", "ana").count { it.estado == CheckLocal.PENDIENTE })
    }

    @Test
    fun marcarNoEsperaALasSeries() = runBlocking {
        anotar("s1")
        rutinas.marcar(ANA, "r1", 25, true) // con las series, la API no cambia un ejercicio ya marcado
        api = { error(404) }
        subidor.subir()
        assertEquals(listOf("series", "check 25"), orden)
    }

    @Test
    fun desmarcarEsperaALasSeriesSoloHastaQueCambieElDia() = runBlocking {
        anotar("s1", "s2", "s3")
        rutinas.marcar(ANA, "r1", 25, false)
        api = { error(404) }
        subidor.subir()
        assertEquals(listOf("series"), orden)
        ahora += 24 * 3_600_000L
        subidor.subir()
        assertEquals(listOf("series", "series", "check 25"), orden)
        assertTrue(estados().all { it == SerieLocal.PENDIENTE }) // las series siguen ahí
    }

    @Test
    fun sinRedNoSePruebanLosChecks() = runBlocking {
        anotar("s1")
        rutinas.marcar(ANA, "r1", 77, true)
        api = { throw IOException() }
        assertEquals(ResultadoSubida.REINTENTAR, subidor.subir())
        assertEquals(listOf("series"), orden)
    }

    @Test
    fun elCompletadoPintadoDuraHastaQueLaRutinaLoTraiga() = runBlocking {
        rutinas.actualizar(ANA)
        anotar("s1", "s2", "s3")
        subidor.subir()
        assertEquals(listOf("series"), orden) // no se sube como check: lo marca la API
        assertEquals(listOf(CheckLocal.SUBIDO), base.checks().de("gym-1", "ana").map { it.estado })
        registro.borrar(ANA, "s3") // la API ya lo marcó: borrar no lo quita
        assertEquals(1, base.checks().de("gym-1", "ana").size)
        rutinas.actualizar(ANA)
        assertTrue(base.checks().de("gym-1", "ana").isEmpty())
    }

    @Test
    fun siSeDescartanLasSeriesElPintadoSeVaAlActualizar() = runBlocking {
        anotar("t1", ejercicio = 30)
        base.series().guardar(fila("t1").copy(estado = SerieLocal.DETENIDA))
        rutinas.descartarDetenidos(ANA)
        rutinas.actualizar(ANA)
        assertTrue(base.checks().de("gym-1", "ana").isEmpty())
    }

    // ─── Cuentas ───

    @Test
    fun lasSeriesDeAnaNoSeEnvianConLaSesionDeBeto() = runBlocking {
        anotar("s1")
        sesion = sesionDe("beto")
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertTrue(envios.isEmpty())
        sesion = sesionDe("ana", marca = "nueva")
        subidor.subir()
        assertEquals("ana", envios.single().second.socioId)
        assertEquals(sesion!!.token, envios.single().first)
    }

    @Test
    fun siCierraSesionMientrasSubeLoSubidoNoQuedaEnElCelular() = runBlocking {
        anotar("s1")
        api = { sesion = null; aceptar(it) }
        subidor.subir()
        assertTrue(todas().isEmpty())
        assertTrue(base.series().sesionesDe("gym-1", "ana").isEmpty())
    }

    @Test
    fun sinSesionNoSeEnviaNadaNiSeBorra() = runBlocking {
        anotar("s1")
        sesion = null
        assertEquals(ResultadoSubida.LISTO, subidor.subir())
        assertTrue(envios.isEmpty())
        assertEquals(listOf(SerieLocal.PENDIENTE), estados())
    }

    @Test
    fun dosSubidasALaVezEnvianUnaSolaVez() = runBlocking {
        anotar("s1")
        api = { delay(100); aceptar(it) }
        coroutineScope { List(2) { async { subidor.subir() } }.awaitAll() }
        assertEquals(1, envios.size)
    }
}
