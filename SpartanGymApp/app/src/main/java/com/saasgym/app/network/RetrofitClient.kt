package com.saasgym.app.network

import android.content.Context
import com.saasgym.app.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

private const val SESION_EXPIRADA = "Tu sesión expiró. Vuelve a iniciar sesión."
private val SIN_SERVICIO = setOf("SUSCRIPCION_VENCIDA", "GIMNASIO_NO_DISPONIBLE")
private const val MAXIMO_AVISO = 8_192L

object RetrofitClient {
    @Volatile private var authToken: String? = null
    @Volatile private var gimnasioSlug: String = SessionStore.SLUG_POR_DEFECTO
    private var appContext: Context? = null

    private val _sesionExpirada = MutableStateFlow(0)

    /**
     * Sube cada vez que la API rechaza el token guardado (401). La navegación lo escucha para
     * volver al inicio de sesión: antes el token se borraba en silencio y la pantalla quedaba
     * llena de errores sin decir por qué.
     */
    val sesionExpirada: StateFlow<Int> = _sesionExpirada.asStateFlow()

    /** Lo que se le dice a quien se quedó sin sesión. */
    @Volatile var avisoDeCierre: String = SESION_EXPIRADA
        private set

    fun init(context: Context) {
        appContext = context.applicationContext
        // Sin esto, al reabrir la app el header volvía a "spartan-gym" y la configuración
        // (logo, colores, nombre) era la de otro gimnasio.
        gimnasioSlug = SessionStore.gimnasio(context.applicationContext)
    }

    /** La sesión con la que salen los pedidos. Guardarla o borrarla del celular es cosa de DatosLocales. */
    @Synchronized
    fun setAuthToken(token: String?) {
        authToken = token
    }

    /** [recordar] solo tras un inicio de sesión correcto: un código mal escrito no se guarda. */
    fun setGimnasioSlug(slug: String, recordar: Boolean = false) {
        val limpio = slug.trim().lowercase()
        if (limpio.isEmpty()) return
        gimnasioSlug = limpio
        if (recordar) appContext?.let { SessionStore.guardarGimnasio(it, limpio) }
    }

    fun gimnasioActual(): String = gimnasioSlug

    /** Si el gimnasio se quedó sin servicio, lo que dice la API: volver a entrar no serviría. */
    private fun avisoDeCierre(cuerpo: String?): String =
        detalleDeError(cuerpo)?.takeIf { codigoDeError(cuerpo) in SIN_SERVICIO } ?: SESION_EXPIRADA

    /** Firma cada pedido y detecta la sesión vencida. */
    internal val interceptor = Interceptor { chain ->
        // La subida de lo pendiente trae su propia sesión: la del dueño de esos datos.
        val propia = chain.request().header("Authorization")
        val token = propia?.removePrefix("Bearer ") ?: authToken
        val builder: Request.Builder = chain.request().newBuilder()
            // Pide el formato de error RFC 9457; ver mensajeDeError().
            .header("Accept", ACCEPT_ERRORES)
            .header("X-Gimnasio-Slug", gimnasioSlug)
        if (propia == null && !token.isNullOrBlank()) {
            builder.addHeader("Authorization", "Bearer $token")
        }
        val response = chain.proceed(builder.build())
        if (response.code == 401 && !token.isNullOrBlank() && soltarVencido(token)) {
            appContext?.let { SessionStore.vencer(it, token) }
            // Sin gastar el cuerpo: la pantalla que hizo el pedido también lo lee.
            avisoDeCierre = avisoDeCierre(runCatching { response.peekBody(MAXIMO_AVISO).string() }.getOrNull())
            _sesionExpirada.value = _sesionExpirada.value + 1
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

    val apiService: SaasGymApi by lazy {
        Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(httpClient)
            .addConverterFactory(GsonConverterFactory.create()) // Convierte de JSON a Kotlin automatico
            .build()
            .create(SaasGymApi::class.java)
    }
}
