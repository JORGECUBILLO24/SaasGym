package com.saasgym.app.viewmodel

import android.app.Application
import android.os.Looper
import androidx.work.testing.WorkManagerTestInitHelper
import com.saasgym.app.datos.ANA
import com.saasgym.app.datos.CheckLocal
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.RutinaGuardada
import com.saasgym.app.datos.baseEnMemoria
import com.saasgym.app.network.AuthResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SaasGymApi
import com.saasgym.app.network.SessionStore
import com.saasgym.app.sesionDe
import com.saasgym.app.tokenDePrueba
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import retrofit2.Response
import java.lang.reflect.Proxy

/** Cómo entra cada tipo de cuenta y qué pasa con lo que dejó la anterior en el celular. */
@RunWith(RobolectricTestRunner::class)
class LoginViewModelTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val base = baseEnMemoria()
    private var respuesta = AuthResponse()
    private val api = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SaasGymApi::class.java)) { _, _, _ ->
        Response.success(respuesta)
    } as SaasGymApi
    private val login by lazy { LoginViewModel(app, api) }

    @Before
    fun preparar() = runBlocking {
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        RetrofitClient.init(app)
        DatosLocales.usar(DatosLocales(app, base))
        // Ana dejó su rutina y un check sin subir, y se le venció la sesión.
        val ana = sesionDe("ana")
        SessionStore.guardar(app, ana)
        SessionStore.vencer(app, ana.token)
        base.rutinas().guardar(listOf(RutinaGuardada("gym-1", "ana", "r1", 0, "2026-12-21", "{}")))
        base.checks().guardar(CheckLocal("gym-1", "ana", "r1", 1, "2026-12-23", true))
    }

    @After
    fun cerrar() { DatosLocales.usar(null); base.close() }

    private fun entrar(usuario: String, rol: String, claveTemporal: Boolean = false) {
        respuesta = AuthResponse(usuario, tokenDePrueba(marca = usuario), "$usuario@ejemplo.test", rol, debeCambiarPassword = claveTemporal)
        login.iniciarSesion("$usuario@ejemplo.test", "x", "spartan-gym")
        esperar()
    }

    private fun esperar() {
        val limite = System.currentTimeMillis() + 10_000
        do { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) } while (login.isLoading && System.currentTimeMillis() < limite)
        assertFalse(login.isLoading)
    }

    private fun rutinasDeAna() = runBlocking { base.rutinas().de("gym-1", "ana").size }
    private fun checksDeAna() = runBlocking { base.checks().de("gym-1", "ana").size }

    @Test
    fun otroSocioEntraYLoDeAnaYaNoEsta() {
        entrar("beto", "ROLE_SOCIO")
        assertTrue(login.loginSuccess)
        assertEquals("beto", SessionStore.cargar(app)?.userId)
        assertEquals(0, rutinasDeAna())
        assertEquals(1, checksDeAna())
    }

    @Test
    fun elEntrenadorEntraIgualQueAntes() {
        entrar("profe", "ROLE_ENTRENADOR")
        assertTrue(login.loginSuccess)
        assertEquals("ROLE_ENTRENADOR", login.userRole)
        val sesion = SessionStore.cargar(app)
        assertEquals("profe", sesion?.userId)
        assertEquals("ROLE_ENTRENADOR", sesion?.role)
        assertEquals("profe@ejemplo.test", sesion?.email)
        assertEquals(0, rutinasDeAna())
    }

    @Test
    fun conGoogleTambienSeLimpiaLoDeLaCuentaAnterior() {
        respuesta = AuthResponse("beto", tokenDePrueba(marca = "beto"), "beto@ejemplo.test", "ROLE_SOCIO")
        login.iniciarSesionConGoogle("token-de-google", "spartan-gym")
        esperar()
        assertTrue(login.loginSuccess)
        assertEquals(0, rutinasDeAna())
        assertEquals(1, checksDeAna())
    }

    @Test
    fun unaCuentaDelPanelWebNoEntraNiBorraLoDeAna() {
        entrar("admin", "ROLE_ADMIN")
        assertFalse(login.loginSuccess)
        assertNotNull(login.errorMessage)
        assertNull(SessionStore.cargar(app))
        assertEquals(1, rutinasDeAna())
        assertEquals(ANA, SessionStore.ultimaCuenta(app))
    }

    @Test
    fun conClaveTemporalSoloEntraAlCambiarla() {
        entrar("beto", "ROLE_SOCIO", claveTemporal = true)
        assertTrue(login.requiereCambioClave)
        assertNull(SessionStore.cargar(app))
        login.cancelarCambioClave()
        assertEquals(ANA, SessionStore.ultimaCuenta(app))
        assertEquals(1, rutinasDeAna())

        entrar("beto", "ROLE_SOCIO", claveTemporal = true)
        respuesta = respuesta.copy(debeCambiarPassword = false)
        login.cambiarClaveTemporal("nueva") {}
        esperar()
        assertTrue(login.loginSuccess)
        assertEquals("beto", SessionStore.cargar(app)?.userId)
        assertEquals(0, rutinasDeAna())
    }
}
