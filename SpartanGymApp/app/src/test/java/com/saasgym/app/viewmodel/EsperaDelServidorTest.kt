package com.saasgym.app.viewmodel

import android.app.Application
import android.os.Looper
import androidx.work.testing.WorkManagerTestInitHelper
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.network.AuthResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SaasGymApi
import com.saasgym.app.tokenDePrueba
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
import org.robolectric.Shadows.shadowOf
import retrofit2.Response
import java.io.IOException
import java.lang.reflect.Proxy
import java.time.Duration
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.COROUTINE_SUSPENDED
import kotlin.coroutines.intrinsics.intercepted
import kotlin.coroutines.resumeWithException

/** La API del plan gratis tarda unos 3,5 minutos en despertar: se la espera y el ingreso se manda una sola vez. */
@RunWith(RobolectricTestRunner::class)
class EsperaDelServidorTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()

    private var fallosAntesDeDespertar = 0
    private var consultas = 0
    private var ingresos = 0
    private var hayInternet = true
    private var ingresoFalla = false

    @Suppress("UNCHECKED_CAST")
    private val api = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SaasGymApi::class.java)) { _, metodo, args ->
        when (metodo.name) {
            "salud" -> if (++consultas <= fallosAntesDeDespertar) throw IOException("dormido") else Response.success("{}".toResponseBody(null))
            "login" -> {
                ingresos++
                // Como Retrofit: el fallo llega por la continuación, no lanzado desde la llamada.
                if (ingresoFalla) { (args.last() as Continuation<Any?>).intercepted().resumeWithException(IOException("se cortó")); COROUTINE_SUSPENDED }
                else Response.success(AuthResponse("ana", tokenDePrueba(marca = "ana"), "ana@ejemplo.test", "ROLE_SOCIO"))
            }
            else -> error("No se esperaba ${metodo.name}")
        }
    } as SaasGymApi
    private var cortesDeRed = 0
    private val login by lazy { LoginViewModel(app, api) { if (cortesDeRed > 0) { cortesDeRed--; false } else hayInternet } }

    @Before
    fun preparar() {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        RetrofitClient.init(app)
        DatosLocales.usar(DatosLocales(app, base))
    }

    @After
    fun cerrar() { DatosLocales.usar(null); base.close() }

    private fun pasan(segundos: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(segundos))

    private fun ingresar() = login.iniciarSesion("ana@ejemplo.test", "x", "spartan-gym")

    /** Lo que se guarda al entrar va en otros hilos. */
    private fun terminar() {
        val limite = System.currentTimeMillis() + 10_000
        do { pasan(1); Thread.sleep(10) } while (login.isLoading && System.currentTimeMillis() < limite)
    }

    @Test
    fun conElServidorDormidoElIngresoSeMandaUnaSolaVezAlResponder() {
        fallosAntesDeDespertar = 30
        ingresar()
        pasan(30)
        assertTrue(login.isLoading)
        assertEquals(0, ingresos)

        pasan(150)
        terminar()

        assertEquals(1, ingresos)
        assertTrue(login.loginSuccess)
    }

    @Test
    fun cancelarDejaDeEsperarYNoMandaNada() {
        fallosAntesDeDespertar = 30
        ingresar()
        pasan(10)

        login.cancelarEspera()
        pasan(400)

        assertFalse(login.isLoading)
        assertEquals(0, ingresos)
        assertEquals(null, login.errorMessage)
    }

    @Test
    fun laPantallaEmpiezaADespertarloAntesDeQueSeToqueEntrar() {
        fallosAntesDeDespertar = 5

        login.alAbrirPantalla()
        pasan(60)

        assertEquals(6, consultas)
        assertEquals(0, ingresos)
    }

    @Test
    fun sinInternetPideRevisarLaConexionSinEsperar() {
        hayInternet = false
        fallosAntesDeDespertar = Int.MAX_VALUE

        ingresar()
        pasan(2)

        assertFalse(login.isLoading)
        assertEquals("No hay conexión a internet. Revisa tu conexión.", login.errorMessage)
        assertEquals(0, ingresos)
    }

    @Test
    fun unCorteDeUnInstanteNoInterrumpeLaEspera() {
        fallosAntesDeDespertar = 3
        cortesDeRed = 1

        ingresar()
        pasan(30)
        terminar()

        assertEquals(1, ingresos)
        assertEquals(null, login.errorMessage)
    }

    @Test
    fun siFallaElIngresoConInternetNoPideRevisarLaConexion() {
        ingresoFalla = true
        ingresar()
        terminar()

        assertEquals("No se pudo conectar con el servidor. Inténtalo de nuevo en un momento.", login.errorMessage)
    }

    @Test
    fun aLosCincoMinutosSeRindeSinCulparAlInternet() {
        fallosAntesDeDespertar = Int.MAX_VALUE
        ingresar()

        pasan(290)
        assertTrue(login.isLoading)
        pasan(20)

        assertFalse(login.isLoading)
        assertEquals("El servidor no respondió. Inténtalo de nuevo en un momento.", login.errorMessage)
        assertEquals(0, ingresos)
    }
}
