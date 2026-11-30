package com.saasgym.app.network

import android.content.Context
import com.saasgym.app.BuildConfig
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {
    private var authToken: String? = null
    private var gimnasioSlug: String = "spartan-gym"
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun setAuthToken(token: String?) {
        authToken = token
        if (token.isNullOrBlank()) {
            appContext?.let(SessionStore::limpiar)
        }
    }

    fun setGimnasioSlug(slug: String) {
        gimnasioSlug = slug.trim().lowercase()
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .addInterceptor(Interceptor { chain ->
                val token = authToken
                val builder: Request.Builder = chain.request().newBuilder()
                    // Pide el formato de error RFC 9457; ver mensajeDeError().
                    .header("Accept", ACCEPT_ERRORES)
                    .header("X-Gimnasio-Slug", gimnasioSlug)
                if (!token.isNullOrBlank()) {
                    builder.addHeader("Authorization", "Bearer $token")
                }
                val response = chain.proceed(builder.build())
                if (response.code == 401 && !token.isNullOrBlank()) {
                    authToken = null
                    appContext?.let(SessionStore::limpiar)
                }
                response
            })
            // OkHttp corta a los 10 s por defecto. En el plan gratis de Render la API se duerme
            // y el primer pedido espera a que arranque (2-3 min): con 10 s el primer login
            // siempre fallaba por timeout aunque la API respondiera bien un rato después.
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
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
