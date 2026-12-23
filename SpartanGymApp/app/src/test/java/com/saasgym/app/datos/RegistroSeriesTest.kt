package com.saasgym.app.datos

import com.saasgym.app.entrenamiento.Marca
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.network.ResumenEjercicio
import com.saasgym.app.network.ResumenEntrenamientosResponse
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.network.SerieDeLaApi
import com.saasgym.app.network.SesionDeEjercicio
import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.sesionDe
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import retrofit2.Response
import java.math.BigDecimal

/** Las series se guardan primero en el celular: sesiones, última vez, correcciones y marca automática. */
@RunWith(RobolectricTestRunner::class)
class RegistroSeriesTest {
    private val base = baseEnMemoria()
    private var sesion: SesionGuardada? = sesionDe("ana")
    private var activa: Cuenta? = ANA
    private var ahora = instante("2026-12-21", 19) // lunes, 7 p. m.
    private var programadas = 0
    private var resumen: Response<ResumenEntrenamientosResponse> = Response.success(ResumenEntrenamientosResponse(emptyList()))
    private var plan = rutinaConSeries("r1", 25L to 3, 30L to null)

    private val rutinas = RepositorioRutinas(base, { activa }, { Response.success(listOf(plan)) }, hoy = { diaDe(ahora) })
    private val anterioresPedidas = mutableListOf<Pair<Long, String>>()
    private var anterior: () -> Response<List<SesionDeEjercicio>> = { Response.success(emptyList()) }
    private val registro = RegistroSeries(base, { activa }, { sesion }, { resumen }, { _, ejercicio, antesDe ->
        anterioresPedidas += ejercicio to antesDe
        anterior()
    }, { programadas++ }, { ahora })

    @After fun cerrar() = base.close()

    private fun prueba(bloque: suspend () -> Unit) = runBlocking { rutinas.actualizar(ANA); bloque() }
    private suspend fun ver(cuenta: Cuenta = ANA, rutina: String = "r1") = withTimeout(10_000) { registro.observar(cuenta, rutina).first() }
    private suspend fun anotar(id: String, marca: Marca = Marca(4000, 10), ejercicio: Long = 25, de: RutinaResumenResponse = plan): Boolean {
        ahora += 60_000
        return registro.guardar(ANA, id, de, ejercicio, marca)
    }
    private suspend fun fila(id: String) = base.series().una("gym-1", "ana", id)
    private suspend fun sesiones() = base.series().sesionesDe("gym-1", "ana")
    private fun deLaApi(sesion: String, fecha: String, vararg marcas: Marca, ejercicio: Long = 25) = Response.success(
        ResumenEntrenamientosResponse(listOf(ResumenEjercicio(ejercicio, SesionDeEjercicio(sesion, fecha, marcas.mapIndexed { i, m ->
            SerieDeLaApi("$sesion-$i", i + 1, BigDecimal.valueOf(m.pesoCentesimas.toLong(), 2), m.repeticiones, 1)
        }))))
    )

    // ─── Avance de la semana ───

    private suspend fun avance() = withTimeout(10_000) { rutinas.observar(ANA).first() }.rutinas.single().progresoSemana!!

    /** 25 pide 3 series y 30 no dice cuántas: cada uno vale la mitad. Todo pasa sin conexión. */
    @Test
    fun elProgresoAvanzaConCadaSerieGuardada() = prueba {
        anotar("s1")
        assertEquals(1 / 6.0, avance(), 0.0001)
        anotar("s2")
        assertEquals(2 / 6.0, avance(), 0.0001)
        anotar("s3")
        assertEquals(0.5, avance(), 0.0001)
        anotar("s4") // una de más no suma
        assertEquals(0.5, avance(), 0.0001)
        anotar("t1", ejercicio = 30)
        assertEquals(1.0, avance(), 0.0001)
    }

    @Test
    fun terminarNoBorraElAvanceYBorrarUnaSerieLoBaja() = prueba {
        anotar("s1")
        anotar("s2")
        registro.terminar(ANA, "r1")
        assertEquals(2 / 6.0, avance(), 0.0001)
        registro.borrar(ANA, "s2")
        assertEquals(1 / 6.0, avance(), 0.0001)
    }

    @Test
    fun laSemanaNuevaEmpiezaEnCeroYLoDesmarcadoNoSuma() = prueba {
        repeat(3) { anotar("s$it") }
        rutinas.marcar(ANA, "r1", 25, false)
        assertEquals(0.0, avance(), 0.0001)
        anotar("t1", ejercicio = 30)
        assertEquals(0.5, avance(), 0.0001)
        ahora = instante("2026-12-28", 8)
        assertEquals(0.0, avance(), 0.0001)
    }

    // ─── El día ───

    @Test
    fun elDiaEsElDelGimnasioYNoElDelTelefono() {
        val antes = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Tokyo"))
            assertEquals("2026-12-21", diaDe(instante("2026-12-21", 1)))
            assertEquals("2026-12-21", diaDe(instante("2026-12-21", 23)))
        } finally {
            java.util.TimeZone.setDefault(antes)
        }
    }

    @Test
    fun siPasaLaMedianocheEntrenandoSigueLaRutinaDelDiaEnQueEmpezo() = runBlocking {
        val semana = rutinaConSeries("r1", 25L to 3, 30L to 2)
        plan = semana.copy(ejercicios = semana.ejercicios!!.mapIndexed { i, e -> e.copy(diaSemana = i + 1) }) // lunes y martes
        rutinas.actualizar(ANA)
        ahora = instante("2026-12-21", 23) + 58 * 60_000
        anotar("s1", de = ver().plan!!)
        ahora += 10 * 60_000
        assertEquals(1, ver().dia)
        assertEquals(listOf(25L), ver().plan!!.ejercicios!!.map { it.ejercicioId })
        registro.terminar(ANA, "r1")
        assertEquals(2, ver().dia)
        assertEquals(listOf(30L), ver().plan!!.ejercicios!!.map { it.ejercicioId })
        ahora = instante("2026-12-23", 8)
        assertTrue(ver().plan!!.ejercicios!!.isEmpty())
        assertEquals(1, ver().sigue!!.dia)
    }

    // ─── Guardar ───

    @Test
    fun laSerieSeVeAlInstanteYQuedaPorSubir() = prueba {
        assertTrue(anotar("s1"))
        val datos = ver()
        assertEquals(listOf(Marca(4000, 10)), datos.series.map { it.marca })
        assertEquals(1, datos.porSubir)
        assertEquals(1, programadas)
        assertEquals(1, fila("s1")!!.numero)
        assertEquals(1, fila("s1")!!.revision)
    }

    @Test
    fun elDobleToqueGuardaUnaSolaSerie() = prueba {
        coroutineScope { List(4) { async { registro.guardar(ANA, "s1", plan, 25, Marca(4000, 10)) } }.awaitAll() }
        assertEquals(1, ver().series.size)
        assertEquals(1, sesiones().size)
        // Tampoco si el segundo toque llega después de corregirla.
        registro.corregir(ANA, "s1", Marca(4250, 9))
        registro.guardar(ANA, "s1", plan, 25, Marca(4000, 10))
        assertEquals(Marca(4250, 9), fila("s1")!!.marca)
    }

    @Test
    fun conOtraCuentaActivaNoSeGuarda() = prueba {
        activa = BETO
        assertFalse(anotar("s1"))
        activa = null
        assertFalse(anotar("s1"))
        assertTrue(base.series().de("gym-1", "ana").isEmpty())
    }

    @Test
    fun unFalloAlProgramarLaSubidaNoDiceQueNoSeGuardo() = prueba {
        val fragil = RegistroSeries(base, { activa }, { sesion }, { resumen }, { _, _, _ -> anterior() }, { error("WorkManager") }, { ahora })
        assertTrue(fragil.guardar(ANA, "s1", plan, 25, Marca(4000, 10)))
        assertEquals(1, ver().series.size)
    }

    // ─── Cuándo empieza otra sesión ───

    @Test
    fun sinSeriesNoHaySesion() = prueba {
        assertNull(ver().sesionId)
        assertTrue(sesiones().isEmpty())
    }

    @Test
    fun menosDeCuatroHorasEsLaMismaSesion() = prueba {
        anotar("s1")
        val inicio = ahora
        ahora += 4 * HORA - 60_001
        anotar("s2")
        assertEquals(1, sesiones().size)
        assertEquals(inicio, sesiones()[0].iniciadaEn)
        ahora += 4 * HORA // desde la última serie, no desde la primera
        assertNull(ver().sesionId)
        anotar("s3")
        assertEquals(2, sesiones().size)
        assertEquals(listOf("s3"), ver().series.map { it.id })
        assertEquals(1, fila("s3")!!.numero)
    }

    @Test
    fun terminarCierraLaSesionYOtraRutinaTieneLaSuya() = prueba {
        anotar("s1")
        anotar("x1", de = rutinaConSeries("r2", 25L to 3))
        assertEquals(2, sesiones().size)
        registro.terminar(ANA, "r1")
        assertNull(ver().sesionId)
        assertEquals(listOf("x1"), ver(rutina = "r2").series.map { it.id }) // la otra sigue abierta
        anotar("s2")
        assertEquals(3, sesiones().size)
    }

    @Test
    fun siElRelojRetrocedeMuchoEsOtraSesion() = prueba {
        ahora += 365 * 24 * HORA
        anotar("s1")
        ahora -= 365 * 24 * HORA
        anotar("s2")
        assertEquals(2, sesiones().size)
    }

    // ─── El entrenador cambia la rutina ───

    @Test
    fun seTerminaConLaRutinaQueSeAbrio() = prueba {
        anotar("s1")
        plan = rutinaConSeries("r1", 99L to 4)
        rutinas.actualizar(ANA)
        assertEquals(listOf(25L, 30L), ver().plan!!.ejercicios!!.map { it.ejercicioId })
        registro.terminar(ANA, "r1")
        assertEquals(listOf(99L), ver().plan!!.ejercicios!!.map { it.ejercicioId })
    }

    @Test
    fun siQuitanLaRutinaIgualSePuedeTerminar() = prueba {
        anotar("s1")
        base.rutinas().borrar("gym-1", "ana")
        assertEquals("r1", ver().plan!!.id)
        assertTrue(anotar("s2"))
        registro.terminar(ANA, "r1")
        assertNull(ver().plan)
    }

    // ─── La vez pasada ───

    @Test
    fun laVezPasadaSaleDeLaApiODelCelularLaMasReciente() = prueba {
        resumen = deLaApi("api-1", "2026-12-18", Marca(4000, 10), Marca(4000, 8))
        registro.actualizarResumen(ANA)
        assertEquals(listOf(Marca(4000, 10), Marca(4000, 8)), ver().vezPasada[25])
        anotar("s1", Marca(5000, 5))
        assertEquals(listOf(Marca(4000, 10), Marca(4000, 8)), ver().vezPasada[25]) // la de hoy no cuenta
        registro.terminar(ANA, "r1")
        assertEquals(listOf(Marca(5000, 5)), ver().vezPasada[25])
        plan = rutinaConSeries("r2", 25L to 3)
        rutinas.actualizar(ANA)
        assertEquals(listOf(Marca(5000, 5)), ver(rutina = "r2").vezPasada[25]) // en cualquier rutina
    }

    @Test
    fun alSubirLaDeHoyNoSePierdeLaVezPasada() = prueba {
        resumen = deLaApi("api-1", "2026-12-18", Marca(4000, 10))
        registro.actualizarResumen(ANA)
        anotar("s1", Marca(5000, 5))
        // Ya subió y la API la cuenta como la última.
        resumen = deLaApi(ver().sesionId!!, "2026-12-21", Marca(5000, 5))
        registro.actualizarResumen(ANA)
        assertEquals(listOf(Marca(4000, 10)), ver().vezPasada[25])
    }

    /** El celular no tenía nada guardado y el resumen llegó cuando la serie de hoy ya había subido. */
    @Test
    fun siElResumenLlegaTardeSePideLaSesionAnterior() = prueba {
        anotar("s1", Marca(5000, 5))
        resumen = deLaApi(ver().sesionId!!, "2026-12-21", Marca(5000, 5))
        anterior = { Response.success(listOf(SesionDeEjercicio("api-1", "2026-12-18", listOf(SerieDeLaApi("v1", 1, BigDecimal("40.00"), 10, 1))))) }
        registro.actualizarResumen(ANA)
        assertEquals(listOf(25L to "2026-12-21"), anterioresPedidas)
        assertEquals(listOf(Marca(4000, 10)), ver().vezPasada[25])
        registro.actualizarResumen(ANA) // ya la tiene: no se vuelve a pedir
        assertEquals(1, anterioresPedidas.size)
        assertEquals(listOf(Marca(4000, 10)), ver().vezPasada[25])
    }

    @Test
    fun siFallaElPedidoDeLaAnteriorElResumenIgualSeGuarda() = prueba {
        anotar("s1")
        resumen = deLaApi(ver().sesionId!!, "2026-12-21", Marca(4000, 10))
        anterior = { throw java.io.IOException("sin red") }
        registro.actualizarResumen(ANA)
        assertEquals(1, base.resumen().de("gym-1", "ana").size)
    }

    @Test
    fun siLaUltimaVezNoEsLaDeHoyNoSePideNadaMas() = prueba {
        resumen = deLaApi("api-1", "2026-12-18", Marca(4000, 10))
        registro.actualizarResumen(ANA)
        assertTrue(anterioresPedidas.isEmpty())
    }

    @Test
    fun loCorregidoEnElCelularMandaSobreLoQueDiceLaApi() = prueba {
        anotar("s1", Marca(5000, 5)); anotar("s2", Marca(5000, 4))
        val id = ver().sesionId!!
        registro.terminar(ANA, "r1")
        resumen = Response.success(ResumenEntrenamientosResponse(listOf(ResumenEjercicio(25, SesionDeEjercicio(id, "2026-12-21", listOf(
            SerieDeLaApi("s1", 1, BigDecimal("50.00"), 5, 1), SerieDeLaApi("s2", 2, BigDecimal("50.00"), 4, 1),
            SerieDeLaApi("s3", 3, BigDecimal("45.00"), 8, 1) // de antes de cerrar sesión: ya no está en el celular
        ))))))
        registro.actualizarResumen(ANA)
        registro.corregir(ANA, "s1", Marca(5250, 5))
        registro.borrar(ANA, "s2")
        assertEquals(listOf(Marca(5250, 5), Marca(4500, 8)), ver().vezPasada[25])
    }

    @Test
    fun elResumenNoSeGuardaSiCambioLaCuentaOFallo() = prueba {
        resumen = deLaApi("api-1", "2026-12-18", Marca(4000, 10))
        activa = null
        registro.actualizarResumen(ANA)
        assertTrue(base.resumen().de("gym-1", "ana").isEmpty())
        activa = ANA
        sesion = sesionDe("beto")
        registro.actualizarResumen(ANA)
        assertTrue(base.resumen().de("gym-1", "ana").isEmpty())
        sesion = sesionDe("ana")
        registro.actualizarResumen(ANA)
        resumen = Response.error(500, "".toResponseBody(null))
        registro.actualizarResumen(ANA)
        assertEquals(1, base.resumen().de("gym-1", "ana").size)
    }

    // ─── Corregir, borrar y deshacer ───

    @Test
    fun corregirSubeLaRevisionYVuelveAQuedarPorSubir() = prueba {
        anotar("s1")
        base.series().guardar(fila("s1")!!.copy(estado = SerieLocal.SUBIDA))
        assertEquals(0, ver().porSubir)
        assertTrue(registro.corregir(ANA, "s1", Marca(4250, 9)))
        assertEquals(2, fila("s1")!!.revision)
        assertEquals(Marca(4250, 9), fila("s1")!!.marca)
        assertEquals(1, ver().porSubir)
        registro.corregir(ANA, "s1", Marca(4250, 9)) // sin cambios no hay nada que subir
        assertEquals(2, fila("s1")!!.revision)
        assertFalse(registro.corregir(ANA, "no-existe", Marca(1, 1)))
    }

    @Test
    fun borrarEsUnaCorreccionYSePuedeDeshacer() = prueba {
        anotar("s1"); anotar("s2"); anotar("s3")
        registro.borrar(ANA, "s2")
        assertEquals(listOf("s1", "s3"), ver().series.map { it.id })
        assertTrue(fila("s2")!!.eliminada)
        assertEquals(2, fila("s2")!!.revision)
        registro.restaurar(ANA, "s2")
        assertEquals(listOf("s1", "s2", "s3"), ver().series.map { it.id })
        assertEquals(3, fila("s2")!!.revision)
        registro.borrar(ANA, "s1")
        anotar("s4")
        assertEquals(4, fila("s4")!!.numero) // el número no se repite: la pantalla las renumera
    }

    // ─── Completado ───

    private suspend fun hechos() = withTimeout(10_000) { rutinas.observar(ANA).first() }.hechos("r1")
    private suspend fun checks() = base.checks().de("gym-1", "ana").map { it.estado to it.completado }

    @Test
    fun alLlegarALasSeriesPlaneadasSePintaPeroNoSeSubeUnCheck() = prueba {
        anotar("s1"); anotar("s2")
        assertTrue(hechos().isEmpty())
        anotar("s3")
        assertEquals(setOf(25L), hechos())
        assertEquals(setOf(25L), ver().hechos)
        assertEquals(listOf(CheckLocal.AUTOMATICO to true), checks())
        assertEquals(3, ver().porSubir) // las tres series, no el check: lo marca la API
        anotar("t1", ejercicio = 30) // la rutina no dice cuántas: basta una
        assertEquals(setOf(25L, 30L), hechos())
    }

    @Test
    fun deshacerLaUltimaSerieQuitaLoQueSoloSeHabiaPintado() = prueba {
        anotar("s1"); anotar("s2"); anotar("s3")
        registro.borrar(ANA, "s3")
        assertTrue(hechos().isEmpty())
        registro.restaurar(ANA, "s3")
        assertEquals(setOf(25L), hechos())
    }

    @Test
    fun borrarUnaSerieNoQuitaElCompletadoQueYaTieneLaApi() = prueba {
        anotar("s1"); anotar("s2"); anotar("s3")
        base.checks().de("gym-1", "ana").forEach { base.checks().guardar(it.copy(estado = CheckLocal.SUBIDO)) }
        registro.borrar(ANA, "s3")
        assertEquals(setOf(25L), hechos())
    }

    @Test
    fun loQueElSocioDesmarcaNoSeVuelveAMarcarPorOtraSerie() = prueba {
        anotar("s1"); anotar("s2"); anotar("s3")
        rutinas.marcar(ANA, "r1", 25, false)
        assertTrue(hechos().isEmpty())
        anotar("s4")
        assertTrue(hechos().isEmpty())
        assertEquals(listOf(CheckLocal.PENDIENTE to false), checks())
    }

    @Test
    fun siHabiaDesmarcadoAntesDeTerminarLasSeriesSeMarca() = prueba {
        rutinas.marcar(ANA, "r1", 25, false)
        anotar("s1"); anotar("s2"); anotar("s3")
        assertEquals(setOf(25L), hechos())
        assertEquals(listOf(CheckLocal.AUTOMATICO to true), checks())
    }

    @Test
    fun lasSeriesDeLaMismaRutinaYDiaSeSumanAunqueHayaDosSesiones() = prueba {
        anotar("s1"); anotar("s2")
        registro.terminar(ANA, "r1")
        anotar("s3")
        assertEquals(setOf(25L), hechos())
    }

    @Test
    fun siCruzaLaMedianocheElCheckEsDelDiaEnQueEmpezo() = prueba {
        ahora = instante("2026-12-21", 23) + 58 * 60_000
        anotar("s1"); anotar("s2"); anotar("s3")
        assertEquals("2026-12-22", diaDe(ahora))
        assertEquals("2026-12-21", base.checks().de("gym-1", "ana").single().fecha)
    }

    // ─── Unidad y cuentas ───

    @Test
    fun laUnidadSePreguntaUnaVezPorCuenta() = prueba {
        assertNull(ver().unidad)
        registro.elegirUnidad(ANA, Unidad.LB)
        assertEquals(Unidad.LB, ver().unidad)
        assertNull(ver(BETO).unidad)
        registro.elegirUnidad(ANA, Unidad.KG)
        assertEquals(Unidad.KG, ver().unidad)
    }

    @Test
    fun lasSeriesDeAnaNoSeVenDesdeOtraCuenta() = prueba {
        anotar("s1")
        val deBeto = ver(BETO)
        assertTrue(deBeto.series.isEmpty() && deBeto.vezPasada.isEmpty())
        assertEquals(0, deBeto.porSubir)
        activa = BETO
        assertFalse(registro.corregir(BETO, "s1", Marca(1, 1)))
        assertFalse(registro.borrar(BETO, "s1"))
        assertEquals(Marca(4000, 10), fila("s1")!!.marca)
    }

    @Test
    fun loRechazadoSePuedeReintentarODescartar() = prueba {
        anotar("s1"); anotar("s2")
        base.series().guardar(fila("s1")!!.copy(estado = SerieLocal.DETENIDA, motivo = "Ese ejercicio no existe."))
        assertEquals(1, ver().detenidas)
        val visto = withTimeout(10_000) { rutinas.observar(ANA).first() }
        assertEquals(1 to 0, visto.series.detenidos to visto.checks.detenidos)
        assertEquals("Ese ejercicio no existe.", visto.motivo)
        rutinas.reintentarDetenidos(ANA)
        assertEquals(SerieLocal.PENDIENTE, fila("s1")!!.estado)
        base.series().guardar(fila("s1")!!.copy(estado = SerieLocal.DETENIDA))
        rutinas.descartarDetenidos(ANA)
        assertNull(fila("s1"))
        assertNotEquals(null, fila("s2"))
    }

    private companion object { const val HORA = 3_600_000L }
}
