package com.saasgym.app.ui.screen

import androidx.compose.ui.test.assertIsDisplayed
import android.app.Application
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.saasgym.app.datos.ANA
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.network.EstadoObjetivoResponse
import com.saasgym.app.network.ObjetivoFisicoRequest
import com.saasgym.app.network.ObjetivoFisicoResponse
import com.saasgym.app.network.ResumenDiaComidasResponse
import com.saasgym.app.ui.theme.SaasGymAppTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.Response

/** Las calorías son una estimación: se dicen así, con su aviso, y nunca para bajar de peso con bajo peso. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h740dp-xhdpi")
class ObjetivoEstimacionTest {
    @get:Rule val pantalla = createComposeRule()

    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()
    private lateinit var datosLocales: DatosLocales
    private var enviado: ObjetivoFisicoRequest? = null

    @Before fun preparar() { datosLocales = prepararApp(app, base) }
    @After fun cerrar() { DatosLocales.usar(null); base.close() }

    private fun objetivo(imc: Double, edad: Int = 30, kcal: Int = 1987, gasto: Int = 2337) = ObjetivoFisicoResponse(
        id = "o1", fecha = "2026-12-20T10:00:00", objetivo = "BAJAR_PESO", alturaCm = 175.0, pesoKg = 70.0, edad = edad,
        sexo = "MASCULINO", actividad = "MODERADA", imc = imc, categoriaImc = "Peso normal", grasaCorporalPct = 20.0,
        metabolismoBasalKcal = 1600, gastoDiarioKcal = gasto, caloriasObjetivoKcal = kcal,
        proteinaG = 153, carbohidratosG = 221, grasasG = 58
    )

    private fun abrir(estado: EstadoObjetivoResponse, avisoVisto: Boolean = true) {
        if (avisoVisto) marcarAvisoEstimacionVisto(app)
        val api = apiFalsa { metodo, args ->
            when (metodo) {
                "estadoObjetivoFisico" -> Response.success(estado)
                "registrarObjetivoFisico" -> {
                    enviado = args[0] as ObjetivoFisicoRequest
                    Response.success(objetivo(22.0))
                }
                else -> throw java.io.IOException("sin red")
            }
        }
        pantalla.setContent {
            SaasGymAppTheme {
                Surface {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ObjetivoFisicoUsuario(onVolver = {}, onRegistrado = {}, api = api)
                    }
                }
            }
        }
    }

    private fun con(o: ObjetivoFisicoResponse, avisoVisto: Boolean = true) =
        abrir(EstadoObjetivoResponse(iaDisponible = false, ultimo = o), avisoVisto)

    @Test
    fun conPesoNormalLosNumerosSonAproximadosYConAviso() {
        con(objetivo(23.0))
        pantalla.esperarTexto("Aprox. 2,000 kcal")
        pantalla.esperarTexto(AVISO_ESTIMACION)
        pantalla.esperarTexto("Déficit moderado")
        assertFalse(pantalla.hay("1987") || pantalla.hay("1,987") || pantalla.hay("profesional"))
        pantalla.esperarTexto("Tus macros del día").performScrollTo().performClick()
        pantalla.esperarTexto("aprox. 155 g")
        assertFalse(pantalla.hay("153"))
        pantalla.esperarTexto("¿Cómo se calcula?").performScrollTo().performClick()
        pantalla.esperarTexto("Mifflin-St Jeor", parte = true)
    }

    @Test
    fun conBajoPesoNuncaHayMetaParaBajarYSeExplica() {
        // Una API que aún no tenga la regla mandaría el déficit: la app tampoco lo muestra.
        con(objetivo(17.5, kcal = 1700, gasto = 2000))
        pantalla.esperarTexto("Aprox. 2,000 kcal")
        pantalla.esperarTexto("Mantenimiento")
        pantalla.esperarTexto("por debajo de lo saludable", parte = true)
        assertFalse(pantalla.hay("Déficit") || pantalla.hay("1,700"))
    }

    @Test
    fun aUnMenorNoSeLeHablaDeDeficit() {
        con(objetivo(21.0, edad = 16, kcal = 2337))
        pantalla.esperarTexto("Aprox. 2,350 kcal")
        pantalla.esperarTexto("Mantenimiento")
        pantalla.esperarTexto("menor de 18", parte = true)
        assertFalse(pantalla.hay("Déficit"))
    }

    @Test
    fun conImcMayorDeCuarentaSeRecomiendaAcompanamiento() {
        con(objetivo(42.0))
        pantalla.esperarTexto("Aprox. 2,000 kcal")
        pantalla.esperarTexto(AVISO_ESTIMACION)
        pantalla.esperarTexto(AVISO_PROFESIONAL)
    }

    @Test
    fun conImcMenorDeDieciseisSoloHayLaRecomendacion() {
        abrir(EstadoObjetivoResponse(iaDisponible = false, recomendacion = "Con un IMC menor de 16 habla con un médico."))
        pantalla.esperarTexto("Con un IMC menor de 16 habla con un médico.")
        assertFalse(pantalla.hay("kcal") || pantalla.hay("paso 1"))
        pantalla.esperarTexto("Actualizar mi objetivo")
    }

    @Test
    fun conImcMenorDeDieciseisTampocoSiLaApiMandaNumeros() {
        con(objetivo(15.0))
        pantalla.esperarTexto("nutricionista", parte = true)
        assertFalse(pantalla.hay("kcal"))
    }

    @Test
    fun laPrimeraVezPideEntenderElAviso() {
        con(objetivo(23.0), avisoVisto = false)
        pantalla.esperarTexto("Entendido").performClick()
        pantalla.waitUntil(5_000) { !pantalla.hay("Entendido") }
        assertTrue(avisoEstimacionVisto(app))
        pantalla.esperarTexto(AVISO_ESTIMACION)
    }

    private fun datos(altura: String, peso: String, etiqueta: String = "Peso kg") {
        abrir(EstadoObjetivoResponse(iaDisponible = false))
        pantalla.esperarTexto(etiqueta)
        pantalla.onNodeWithText("Altura cm").performTextInput(altura)
        pantalla.onNodeWithText(etiqueta).performTextInput(peso)
        pantalla.onNodeWithText("Edad").performTextInput("30")
        pantalla.onNodeWithText("Hombre").performClick()
        pantalla.onNodeWithText("Siguiente").performScrollTo().performClick()
    }

    private fun guardar() {
        pantalla.esperarTexto("Bajar de peso").performScrollTo().performClick()
        pantalla.esperarTexto("Guardar mi objetivo").performScrollTo().performClick()
        pantalla.waitUntil(5_000) { enviado != null }
    }

    @Test
    fun siParecenLibrasOfreceConvertir() {
        datos("175", "220")
        pantalla.esperarTexto("¿El peso eran libras?")
        pantalla.esperarTexto("Sí, son 99.8 kg").performScrollTo().performClick()
        guardar()
        assertEquals(99.8, enviado!!.pesoKg, 0.001)
    }

    @Test
    fun laPreguntaDeLasLibrasQuedaALaVista() {
        datos("175", "220")
        pantalla.waitForIdle()
        pantalla.onNodeWithText("No, son kilos").assertIsDisplayed()
    }

    @Test
    fun siEranKilosSigueConLoEscrito() {
        datos("185", "150")
        pantalla.esperarTexto("No, son kilos").performScrollTo().performClick()
        guardar()
        assertEquals(150.0, enviado!!.pesoKg, 0.001)
    }

    @Test
    fun sinIaNoHayPasoDeFoto() {
        datos("175", "70")
        pantalla.esperarTexto("Tu objetivo · paso 2 de 2")
        guardar()
        assertNull(enviado!!.foto)
        assertFalse(pantalla.hay("foto"))
    }

    @Test
    fun enLibrasSeEscribeEnLibrasYSeEnvianKilos() {
        runBlocking { datosLocales.registro.elegirUnidad(ANA, Unidad.LB) }
        datos("175", "176", etiqueta = "Peso lb")
        guardar()
        assertEquals(79.83, enviado!!.pesoKg, 0.001)
    }

    @Test
    fun siLaApiNoCalculaPorBajoPesoSeMuestraSuRecomendacion() {
        var registrado = false
        val api = apiFalsa { metodo, _ ->
            when (metodo) {
                "estadoObjetivoFisico" -> Response.success(
                    EstadoObjetivoResponse(iaDisponible = false, recomendacion = VE_A_UN_PROFESIONAL.takeIf { registrado })
                )
                "registrarObjetivoFisico" -> {
                    registrado = true
                    Response.error<ObjetivoFisicoResponse>(400, """{"codigo":"PESO_MUY_BAJO","detail":"Guardamos tu peso."}""".toResponseBody())
                }
                else -> throw java.io.IOException("sin red")
            }
        }
        pantalla.setContent {
            SaasGymAppTheme {
                Surface { Column(Modifier.verticalScroll(rememberScrollState())) { ObjetivoFisicoUsuario({}, {}, api = api) } }
            }
        }
        pantalla.esperarTexto("Peso kg")
        pantalla.onNodeWithText("Altura cm").performTextInput("175")
        pantalla.onNodeWithText("Peso kg").performTextInput("45")
        pantalla.onNodeWithText("Edad").performTextInput("30")
        pantalla.onNodeWithText("Hombre").performClick()
        pantalla.onNodeWithText("Siguiente").performScrollTo().performClick()
        // 45 kg con 175 cm: se pregunta, pero convertir daría un peso imposible.
        pantalla.esperarTexto("No, son kilos").performScrollTo().performClick()
        pantalla.esperarTexto("Bajar de peso").performScrollTo().performClick()
        pantalla.esperarTexto("Guardar mi objetivo").performScrollTo().performClick()
        pantalla.esperarTexto(VE_A_UN_PROFESIONAL)
    }

    @Test
    fun elRangoDePesoSeDiceEnLaUnidadElegida() {
        assertEquals("El peso debe estar entre 66 y 661 lb.", validarDatosIniciales("175", "50", "30", "MASCULINO", "", "", Unidad.LB))
        assertNull(validarDatosIniciales("175", "176", "30", "MASCULINO", "", "", Unidad.LB))
    }

    @Test
    fun comidasMuestraLaMetaComoEstimacionConSuAviso() {
        pantalla.setContent {
            SaasGymAppTheme {
                Surface {
                    BarraDelDia(ResumenDiaComidasResponse(metaKcal = 2337, consumidasKcal = 500, restantesKcal = 1837), onIrAObjetivo = {})
                }
            }
        }
        pantalla.esperarTexto("de aprox. 2,350 kcal")
        pantalla.esperarTexto("Te quedan aprox. 1,850 kcal")
        pantalla.esperarTexto(AVISO_ESTIMACION)
    }
}
