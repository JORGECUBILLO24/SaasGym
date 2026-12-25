package com.saasgym.app.network

import android.content.Context
import androidx.annotation.VisibleForTesting
import com.saasgym.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

private const val SESION_EXPIRADA = "Tu sesión expiró. Vuelve a iniciar sesión."
private val SIN_SERVICIO = setOf("SUSCRIPCION_VENCIDA", "GIMNASIO_NO_DISPONIBLE")
private const val MAXIMO_AVISO = 8_192L

object RetrofitClient {
    @Volatile private var authToken: String? = null
    private val _gimnasio = MutableStateFlow("")

    /** El código del gimnasio con el que salen los pedidos; vacío hasta que alguien lo escribe por primera vez. */
    val gimnasio: StateFlow<String> = _gimnasio.asStateFlow()
    private var appContext: Context? = null

    private val _sesionExpirada = MutableStateFlow(0)

    /**
     * Sube cada vez que la API rechaza el token guardado (401). La navegación lo escucha para
     * volver al inicio de sesión: antes el token se borraba en silencio y la pantalla quedaba
     * llena de errores sin decir por qué. También sube si, sin sesión, se sabe que el gimnasio se
     * quedó sin servicio.
     */
    val sesionExpirada: StateFlow<Int> = _sesionExpirada.asStateFlow()

    /** Lo que se le dice a quien se quedó sin sesión. */
    @Volatile var avisoDeCierre: String = SESION_EXPIRADA
        private set

    /** El código que trae la app de un gimnasio con su propia marca; vacío en la app general. */
    var gimnasioFijo: String = ""
        private set

    fun init(context: Context, codigoDeLaApp: String = BuildConfig.CODIGO_GIMNASIO) {
        appContext = context.applicationContext
        // Sin esto, al reabrir la app los pedidos no dirían de qué gimnasio son.
        gimnasioFijo = codigoDeLaApp
        if (codigoDeLaApp.isNotEmpty()) SessionStore.guardarGimnasio(context.applicationContext, codigoDeLaApp)
        _gimnasio.value = SessionStore.gimnasio(context.applicationContext)
    }

    /** La sesión con la que salen los pedidos. Guardarla o borrarla del celular es cosa de DatosLocales. */
    @Synchronized
    fun setAuthToken(token: String?) {
        authToken = token
    }

    fun haySesion(): Boolean = !authToken.isNullOrBlank()

    /** [recordar] solo tras un inicio de sesión correcto: un código mal escrito no se guarda. */
    fun setGimnasioSlug(slug: String, recordar: Boolean = false) {
        val limpio = slug.trim().lowercase()
        if (limpio.isEmpty()) return
        _gimnasio.value = limpio
        if (recordar) appContext?.let { SessionStore.guardarGimnasio(it, limpio) }
    }

    fun gimnasioActual(): String = _gimnasio.value

    /** Lo que dice la API si el gimnasio se quedó sin servicio; null si el rechazo es por otra cosa. */
    private fun motivoSinServicio(respuesta: Response): String? {
        // Sin gastar el cuerpo: la pantalla que hizo el pedido también lo lee.
        val cuerpo = runCatching { respuesta.peekBody(MAXIMO_AVISO).string() }.getOrNull()
        return if (codigoDeError(cuerpo) in SIN_SERVICIO) detalleDeError(cuerpo) ?: SESION_EXPIRADA else null
    }

    /** Un intento de entrar a otro gimnasio no dice nada del que tiene datos en este celular. */
    private fun anotarSinServicio(context: Context) {
        if (SessionStore.gimnasio(context) != gimnasioActual()) return
        SessionStore.marcarSinServicio(context)
        _sesionExpirada.value = _sesionExpirada.value + 1
    }

    /** Firma cada pedido y detecta la sesión vencida. */
    internal val interceptor = Interceptor { chain ->
        // La subida de lo pendiente trae su propia sesión: la del dueño de esos datos.
        val propia = chain.request().header("Authorization")
        val token = propia?.removePrefix("Bearer ") ?: authToken
        val builder: Request.Builder = chain.request().newBuilder()
            // Pide el formato de error RFC 9457; ver mensajeDeError().
            .header("Accept", ACCEPT_ERRORES)
            .apply { gimnasioActual().takeIf { it.isNotEmpty() }?.let { header("X-Gimnasio-Slug", it) } }
        if (propia == null && !token.isNullOrBlank()) {
            builder.addHeader("Authorization", "Bearer $token")
        }
        val response = chain.proceed(builder.build())
        if (response.code == 401 && !token.isNullOrBlank() && soltarVencido(token)) {
            val motivo = motivoSinServicio(response)
            appContext?.let { SessionStore.vencer(it, token, sinServicio = motivo != null) }
            avisoDeCierre = motivo ?: SESION_EXPIRADA
            _sesionExpirada.value = _sesionExpirada.value + 1
        } else if (response.code == 403 && authToken.isNullOrBlank() && motivoSinServicio(response) != null) {
            // La sesión ya había vencido: del corte se entera al intentar entrar.
            appContext?.let(::anotarSinServicio)
        }
        response
    }

    /**
     * Solo cuenta si el token rechazado es el vigente: dos pedidos que fallan a la vez con el mismo
     * token avisan una sola vez, y el rechazo de una sesión anterior no cierra la nueva.
     */
    @Synchronized
    private fun soltarVencido(token: String): Boolean {
        if (token != authToken) return false
        authToken = null
        return true
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(interceptor)
            // OkHttp corta a los 10 s por defecto. En el plan gratis de Render la API se duerme
            // y el primer pedido espera a que arranque (hoy ~3,5 min): con 10 s el primer login
            // siempre fallaba por timeout aunque la API respondiera bien un rato después.
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(EsperaServidor.LECTURA_SEGUNDOS, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    @Volatile private var apiDePrueba: SaasGymApi? = null
    @Volatile private var internetDePrueba: (() -> Boolean)? = null

    /** Para las pruebas: con null se vuelve a la API de verdad y a mirar la red del teléfono. */
    @VisibleForTesting
    fun sustituir(api: SaasGymApi?, internet: (() -> Boolean)? = null) {
        apiDePrueba = api
        internetDePrueba = internet
    }

    fun hayInternet(): Boolean = internetDePrueba?.invoke() ?: appContext?.let(::tieneInternet) ?: true

    val apiService: SaasGymApi get() = apiDePrueba ?: apiReal

    private val apiReal: SaasGymApi by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create()) // Convierte de JSON a Kotlin automatico
            .build()
            .create(SaasGymApi::class.java)
    }
}
