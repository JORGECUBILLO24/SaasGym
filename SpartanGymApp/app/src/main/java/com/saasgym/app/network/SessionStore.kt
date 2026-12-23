package com.saasgym.app.network

import android.content.Context
import android.util.Base64
import com.saasgym.app.datos.Cuenta
import org.json.JSONObject

data class SesionGuardada(
    val token: String,
    val email: String,
    val role: String,
    val userId: String
)

object SessionStore {
    private const val PREFERENCES = "gym_session"
    private const val KEY_TOKEN = "token"
    private const val KEY_EMAIL = "email"
    private const val KEY_ROLE = "role"
    private const val KEY_USER_ID = "user_id"
    private const val KEY_GIMNASIO_ID = "gimnasio_id"
    private const val KEY_SIN_SERVICIO = "sin_servicio"
    private const val KEY_NOMBRE = "nombre"

    // El código del gimnasio vive aparte: no se borra al cerrar sesión, porque el próximo
    // inicio de sesión casi siempre es en el mismo gimnasio y de él depende la marca que se ve.
    private const val PREFERENCES_GIMNASIO = "gym_tenant"
    private const val KEY_SLUG = "slug"

    @Synchronized
    fun guardar(context: Context, sesion: SesionGuardada) {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        prefs.edit()
            .apply { if (prefs.getString(KEY_USER_ID, null) != sesion.userId) remove(KEY_NOMBRE) }
            .putString(KEY_TOKEN, sesion.token)
            .putString(KEY_EMAIL, sesion.email)
            .putString(KEY_ROLE, sesion.role)
            .putString(KEY_USER_ID, sesion.userId)
            .putString(KEY_GIMNASIO_ID, gimnasioDe(context, sesion.token))
            .remove(KEY_SIN_SERVICIO) // si pudo entrar, el gimnasio volvió a tener servicio
            .apply()
    }

    /** Cómo se llama la persona, para saludarla sin conexión. Solo si sigue siendo la cuenta de este celular. */
    @Synchronized
    fun guardarNombre(context: Context, userId: String, nombre: String) {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (userId.isNotBlank() && prefs.getString(KEY_USER_ID, null) == userId) prefs.edit().putString(KEY_NOMBRE, nombre).apply()
    }

    fun nombre(context: Context, userId: String): String? {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        return prefs.getString(KEY_NOMBRE, null)?.takeIf { it.isNotBlank() && prefs.getString(KEY_USER_ID, null) == userId }
    }

    fun cargar(context: Context): SesionGuardada? {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val token = prefs.getString(KEY_TOKEN, null)?.trim().orEmpty()
        if (token.isBlank()) return null
        if (tokenExpirado(token)) {
            vencer(context, token)
            return null
        }
        return SesionGuardada(
            token = token,
            email = prefs.getString(KEY_EMAIL, null).orEmpty(),
            role = prefs.getString(KEY_ROLE, null).orEmpty(),
            userId = prefs.getString(KEY_USER_ID, null).orEmpty()
        )
    }

    /**
     * De quién son los datos guardados en el celular: la última cuenta que entró y no ha cerrado
     * sesión. Null si cerró sesión o si nadie ha entrado.
     */
    fun ultimaCuenta(context: Context): Cuenta? {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        val usuario = prefs.getString(KEY_USER_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        // Las sesiones guardadas por la versión anterior de la app no traen el gimnasio: sale del token.
        val gimnasio = prefs.getString(KEY_GIMNASIO_ID, null) ?: gimnasioDe(context, prefs.getString(KEY_TOKEN, null))
        return Cuenta(gimnasio, usuario)
    }

    /**
     * Con qué cuenta se puede entrenar sin iniciar sesión. Null si el gimnasio se quedó sin servicio:
     * ahí nadie usa la app. Lo que falta subir no se borra; [ultimaCuenta] sigue diciendo de quién es.
     */
    fun cuentaSinConexion(context: Context): Cuenta? = ultimaCuenta(context)?.takeUnless {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).getBoolean(KEY_SIN_SERVICIO, false)
    }

    /** Hasta el próximo inicio de sesión correcto. */
    fun marcarSinServicio(context: Context) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().putBoolean(KEY_SIN_SERVICIO, true).apply()
    }

    /**
     * La sesión venció: se olvida el token, no de quién son los datos guardados en el celular.
     * No hace nada si mientras tanto se guardó otra sesión. [sinServicio]: la API la rechazó porque el
     * gimnasio se quedó sin servicio, no porque venciera.
     */
    @Synchronized
    fun vencer(context: Context, token: String, sinServicio: Boolean = false) {
        val prefs = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (prefs.getString(KEY_TOKEN, null)?.trim() != token) return
        prefs.edit().putString(KEY_GIMNASIO_ID, gimnasioDe(context, token)).remove(KEY_TOKEN).apply()
        if (sinServicio) marcarSinServicio(context)
    }

    /** Cerró sesión: no queda rastro de la cuenta. */
    @Synchronized
    fun limpiar(context: Context) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit().clear().apply()
    }

    fun guardarGimnasio(context: Context, slug: String) {
        val limpio = slug.trim().lowercase()
        if (limpio.isEmpty()) return
        context.getSharedPreferences(PREFERENCES_GIMNASIO, Context.MODE_PRIVATE).edit()
            .putString(KEY_SLUG, limpio)
            .apply()
    }

    /** El código del último gimnasio al que se entró; vacío en una instalación nueva. */
    fun gimnasio(context: Context): String =
        context.getSharedPreferences(PREFERENCES_GIMNASIO, Context.MODE_PRIVATE).getString(KEY_SLUG, null)?.trim().orEmpty()

    private fun tokenExpirado(token: String): Boolean {
        val exp = datosDelToken(token)?.optLong("exp", 0L) ?: return true
        return exp > 0L && exp <= System.currentTimeMillis() / 1000L
    }

    /** El id del gimnasio que viene en el token; el código escrito al entrar solo si faltara. */
    private fun gimnasioDe(context: Context, token: String?): String =
        token?.let(::datosDelToken)?.optString("gimnasioId")?.takeIf { it.isNotBlank() } ?: gimnasio(context)

    private fun datosDelToken(token: String): JSONObject? = try {
        val partes = token.split('.')
        if (partes.size != 3) null else JSONObject(
            String(Base64.decode(partes[1], Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING), Charsets.UTF_8)
        )
    } catch (_: Exception) {
        null
    }
}
