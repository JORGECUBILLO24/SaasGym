package com.saasgym.app.network

import android.content.Context
import com.saasgym.app.datos.Cuenta
import com.saasgym.app.sesionDe
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Con qué sesión sale cada pedido y qué pasa cuando la API la rechaza. */
@RunWith(RobolectricTestRunner::class)
class InterceptorSesionTest {
    private val app: Context = RuntimeEnvironment.getApplication()
    private var codigo = 200
    private var cuerpo = ""
    private var ultimo: Request? = null
    private var mientrasResponde: () -> Unit = {}
    private val http = OkHttpClient.Builder().addInterceptor(RetrofitClient.interceptor).addInterceptor { chain ->
        ultimo = chain.request()
        mientrasResponde()
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(codigo).message("").body(cuerpo.toResponseBody(null)).build()
    }.build()

    private val ana = sesionDe("ana")
    private val beto = sesionDe("beto")

    @Before
    fun preparar() = RetrofitClient.init(app)

    private fun entrar(sesion: SesionGuardada) {
        RetrofitClient.setAuthToken(sesion.token)
        SessionStore.guardar(app, sesion)
    }

    private fun pedir(token: String? = null) {
        val pedido = Request.Builder().url("https://api.test/").apply { token?.let { header("Authorization", "Bearer $it") } }
        http.newCall(pedido.build()).execute().close()
    }

    @Test
    fun unPedidoNormalLlevaLaSesionVigente() {
        entrar(ana)
        pedir()
        assertEquals(listOf("Bearer ${ana.token}"), ultimo!!.headers("Authorization"))
    }

    @Test
    fun laSubidaLlevaSoloSuPropiaSesion() {
        entrar(beto)
        pedir(token = ana.token)
        assertEquals(listOf("Bearer ${ana.token}"), ultimo!!.headers("Authorization"))
    }

    @Test
    fun queRechacenLaSesionDeAnaNoCierraLaDeBeto() {
        entrar(beto)
        val avisos = RetrofitClient.sesionExpirada.value
        codigo = 401
        pedir(token = ana.token)
        assertEquals(avisos, RetrofitClient.sesionExpirada.value)
        assertEquals("beto", SessionStore.cargar(app)?.userId)
    }

    @Test
    fun laSesionVencidaAvisaPeroConservaDeQuienSonLosDatos() {
        entrar(ana)
        val avisos = RetrofitClient.sesionExpirada.value
        codigo = 401
        pedir()
        assertEquals(avisos + 1, RetrofitClient.sesionExpirada.value)
        assertNull(SessionStore.cargar(app))
        assertEquals(Cuenta("gym-1", "ana"), SessionStore.ultimaCuenta(app))
    }

    @Test
    fun siElGimnasioSeQuedoSinServicioElAvisoDiceElMotivo() {
        codigo = 401
        for (motivo in listOf("SUSCRIPCION_VENCIDA", "GIMNASIO_NO_DISPONIBLE")) {
            entrar(ana)
            cuerpo = """{"codigo":"$motivo","detail":"Motivo de la API."}"""
            pedir()
            assertEquals("Motivo de la API.", RetrofitClient.avisoDeCierre)
        }
        entrar(ana)
        cuerpo = """{"codigo":"SESION_INVALIDA","detail":"Otro texto."}"""
        pedir()
        assertEquals("Tu sesión expiró. Vuelve a iniciar sesión.", RetrofitClient.avisoDeCierre)
    }

    @Test
    fun sinServicioNoSeEntrenaSinConexionHastaVolverAEntrar() {
        entrar(ana)
        codigo = 401
        cuerpo = """{"codigo":"GIMNASIO_NO_DISPONIBLE","detail":"Motivo de la API."}"""
        pedir()
        assertNull(SessionStore.cuentaSinConexion(app))
        // Se sabe de quién son las series sin subir: no se pierden.
        assertEquals(Cuenta("gym-1", "ana"), SessionStore.ultimaCuenta(app))

        entrar(ana)
        assertEquals(Cuenta("gym-1", "ana"), SessionStore.cuentaSinConexion(app))
    }

    @Test
    fun siSoloVencioSeSigueEntrenandoSinConexion() {
        entrar(ana)
        codigo = 401
        cuerpo = """{"codigo":"SESION_INVALIDA","detail":"Otro texto."}"""
        pedir()
        assertEquals(Cuenta("gym-1", "ana"), SessionStore.cuentaSinConexion(app))
    }

    /** La sesión ya había vencido: del corte se entera al intentar entrar, que responde 403. */
    @Test
    fun elCorteTambienSeSabeAlIntentarEntrar() {
        SessionStore.guardarGimnasio(app, "gym-uno")
        entrar(ana)
        SessionStore.vencer(app, ana.token)
        RetrofitClient.setAuthToken(null)
        codigo = 403
        cuerpo = """{"codigo":"GIMNASIO_NO_DISPONIBLE","detail":"Motivo de la API."}"""

        RetrofitClient.setGimnasioSlug("gym-dos") // otro gimnasio: el de Ana sigue
        pedir()
        assertEquals(Cuenta("gym-1", "ana"), SessionStore.cuentaSinConexion(app))

        RetrofitClient.setGimnasioSlug("gym-uno")
        cuerpo = """{"codigo":"CORREO_NO_VERIFICADO","detail":"Falta el código."}"""
        pedir()
        assertEquals(Cuenta("gym-1", "ana"), SessionStore.cuentaSinConexion(app))

        cuerpo = """{"codigo":"SUSCRIPCION_VENCIDA","detail":"Motivo de la API."}"""
        pedir()
        assertNull(SessionStore.cuentaSinConexion(app))
    }

    @Test
    fun siBetoEntraMientrasRechazanLaDeAnaLaSuyaSigue() {
        entrar(ana)
        codigo = 401
        mientrasResponde = { entrar(beto) }
        pedir()
        assertNotNull(SessionStore.cargar(app))
        assertEquals("beto", SessionStore.cargar(app)?.userId)
    }
}
