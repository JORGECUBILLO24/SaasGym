package com.saasgym.app.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewModelScope
import com.saasgym.app.network.CambiarPasswordRequest
import com.saasgym.app.network.GoogleLoginRequest
import com.saasgym.app.network.LoginRequest
import com.saasgym.app.network.PasswordRecoveryRequest
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SaasGymApi
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.network.VerificarCorreoRequest
import com.saasgym.app.network.mensajeDeError
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.launch

class LoginViewModel @JvmOverloads constructor(
    application: Application,
    private val api: SaasGymApi = RetrofitClient.apiService,
    private val hayInternet: () -> Boolean = { tieneInternet(application) }
) : AndroidViewModel(application) {

    /** Las consultas a /api/salud en curso: devuelven null si respondió, o por qué se rindieron. */
    private var despertar: Deferred<String?>? = null
    private var ingreso: Job? = null

    /** Segundos que lleva esperando a que el servidor despierte; null si no está esperando. */
    var segundosEsperando by mutableStateOf<Int?>(null)
        private set

    /** Se empieza a despertar al servidor antes de que se termine de escribir. */
    fun alAbrirPantalla() { despertando() }

    /** Deja de esperar: el ingreso ya no se manda. */
    fun cancelarEspera() { ingreso?.cancel() }

    private fun despertando(): Deferred<String?> =
        despertar?.takeIf { it.isActive } ?: viewModelScope.async { consultarSalud() }.also { despertar = it }

    /** Intentos cortos hasta que responda: un pedido largo se cortaba antes de que despertara. */
    private suspend fun consultarSalud(): String? {
        val limite = SystemClock.elapsedRealtime() + ESPERA_MAXIMA_MS
        while (true) {
            val respondio = try {
                withTimeoutOrNull(INTENTO_MS) { api.salud() }?.let { it.code() < 500 } ?: false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
            if (respondio) return null
            // Con mala señal la red desaparece un instante: solo cuenta si sigue sin estar.
            if (!hayInternet()) {
                delay(CORTE_MS)
                if (!hayInternet()) return SIN_INTERNET
            }
            if (SystemClock.elapsedRealtime() >= limite) return "El servidor no respondió. Inténtalo de nuevo en un momento."
            delay(PAUSA_MS)
        }
    }

    private suspend fun esperarServidor(): String? {
        val inicio = SystemClock.elapsedRealtime()
        val espera = despertando()
        val reloj = viewModelScope.launch {
            while (true) {
                segundosEsperando = ((SystemClock.elapsedRealtime() - inicio) / 1000).toInt()
                delay(1000)
            }
        }
        try {
            return espera.await()
        } finally {
            reloj.cancel()
            segundosEsperando = null
        }
    }

    private fun mensajeSinConexion(e: Exception): String =
        when {
            e is java.io.IOException && !hayInternet() -> SIN_INTERNET
            e is java.net.SocketTimeoutException ->
                "El servidor está tardando en responder (puede estar iniciando). Espera un momento e inténtalo de nuevo."
            e is java.io.IOException -> "No se pudo conectar con el servidor. Inténtalo de nuevo en un momento."
            else -> "Ocurrió un error inesperado. Inténtalo de nuevo."
        }

    var isLoading by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)

    /** El usuario entró con una contraseña temporal: la pantalla debe pedir la nueva. */
    var requiereCambioClave by mutableStateOf(false)
        private set
    private var claveTemporal: String = ""
    var loginSuccess by mutableStateOf(false)
    var recoveryMessage by mutableStateOf<String?>(null)

    /** La API rechazó el correo o la contraseña (no un fallo de red ni del gimnasio). */
    var credencialesRechazadas by mutableStateOf(false)
        private set

    /**
     * Correo de una cuenta nueva que todavía no se confirmó: la pantalla pide el código de 6
     * dígitos que la API envió al iniciar sesión. Null cuando no hay nada pendiente.
     */
    var correoPorVerificar by mutableStateOf<String?>(null)
        private set
    var avisoVerificacion by mutableStateOf<String?>(null)
        private set
    private var slugPorVerificar: String = ""

    var userRole by mutableStateOf("")
    var userEmail by mutableStateOf("")
    var userId by mutableStateOf("")

    /** Guarda la sesión y borra del celular lo que dejó otra cuenta. */
    private suspend fun entrar(sesion: SesionGuardada) = DatosLocales.de(getApplication()).entrar(sesion)

    fun iniciarSesion(email: String, pass: String, gimnasioSlug: String) {
        ingreso = viewModelScope.launch {
            isLoading = true
            errorMessage = null
            loginSuccess = false
            credencialesRechazadas = false

            if (email.isBlank() || pass.isBlank() || gimnasioSlug.isBlank()) {
                errorMessage = "Completa el código del gimnasio, tu correo y tu contraseña."
                isLoading = false
                return@launch
            }

            try {
                esperarServidor()?.let { errorMessage = it; return@launch }
                RetrofitClient.setGimnasioSlug(gimnasioSlug)
                val response = api.login(
                    LoginRequest(
                        email = email.trim(),
                        password = pass,
                        gimnasioSlug = gimnasioSlug.trim().lowercase()
                    )
                )

                if (response.isSuccessful && response.body() != null) {
                    val authResponse = response.body()!!
                    val role = authResponse.rol.orEmpty().uppercase().removePrefix("ROLE_")
                    if (role !in setOf("SOCIO", "ENTRENADOR")) {
                        RetrofitClient.setAuthToken(null)
                        errorMessage = "Esta cuenta debe ingresar desde el panel web. La app móvil es para socios y entrenadores."
                        return@launch
                    }

                    RetrofitClient.setGimnasioSlug(gimnasioSlug, recordar = true)
                    userEmail = authResponse.email ?: email.trim()
                    userRole = authResponse.rol.orEmpty()
                    userId = authResponse.id.orEmpty()
                    RetrofitClient.setAuthToken(authResponse.token)
                    if (authResponse.debeCambiarPassword == true) {
                        // No se guarda la sesión: la API bloquea todo hasta cambiar la clave.
                        claveTemporal = pass
                        requiereCambioClave = true
                        return@launch
                    }
                    entrar(SesionGuardada(token = authResponse.token.orEmpty(), email = userEmail, role = userRole, userId = userId))

                    loginSuccess = true
                } else {
                    val cuerpo = response.errorBody()?.string()
                    if (response.code() == 403 && cuerpo?.contains("CORREO_NO_VERIFICADO") == true) {
                        // Contraseña correcta, pero falta confirmar el correo con el código.
                        slugPorVerificar = gimnasioSlug
                        avisoVerificacion = null
                        correoPorVerificar = email.trim()
                        return@launch
                    }
                    val detalle = mensajeDeError(cuerpo)
                    errorMessage = when (response.code()) {
                        400, 401 -> {
                            credencialesRechazadas = true
                            "Correo o contraseña incorrectos."
                        }
                        // 404: no existe un gimnasio activo con ese código; 429: demasiados intentos.
                        else -> detalle ?: "No se pudo iniciar sesión (${response.code()}). Inténtalo de nuevo."
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = mensajeSinConexion(e)
            } finally {
                isLoading = false
            }
        }
    }

    /**
     * Entrar con la cuenta de Google del teléfono: la API acepta el token si el correo verificado
     * de Google es el mismo de la cuenta del gimnasio. No se crean cuentas desde aquí.
     */
    fun iniciarSesionConGoogle(idToken: String, gimnasioSlug: String) {
        ingreso = viewModelScope.launch {
            isLoading = true
            errorMessage = null
            loginSuccess = false
            credencialesRechazadas = false
            if (gimnasioSlug.isBlank()) {
                errorMessage = "Escribe primero el código de tu gimnasio."
                isLoading = false
                return@launch
            }
            try {
                esperarServidor()?.let { errorMessage = it; return@launch }
                RetrofitClient.setGimnasioSlug(gimnasioSlug)
                val response = api.loginGoogle(GoogleLoginRequest(idToken))
                val sesion = response.body()
                if (response.isSuccessful && sesion != null) {
                    val role = sesion.rol.orEmpty().uppercase().removePrefix("ROLE_")
                    if (role !in setOf("SOCIO", "ENTRENADOR")) {
                        RetrofitClient.setAuthToken(null)
                        errorMessage = "Esta cuenta debe ingresar desde el panel web. La app móvil es para socios y entrenadores."
                        return@launch
                    }
                    RetrofitClient.setGimnasioSlug(gimnasioSlug, recordar = true)
                    userEmail = sesion.email.orEmpty()
                    userRole = sesion.rol.orEmpty()
                    userId = sesion.id.orEmpty()
                    entrar(SesionGuardada(token = sesion.token.orEmpty(), email = userEmail, role = userRole, userId = userId))
                    loginSuccess = true
                } else {
                    errorMessage = mensajeDeError(response.errorBody()?.string())
                        ?: "No se pudo entrar con Google (${response.code()})."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = mensajeSinConexion(e)
            } finally {
                isLoading = false
            }
        }
    }

    fun verificarCorreo(codigo: String) {
        val correo = correoPorVerificar ?: return
        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            avisoVerificacion = null
            try {
                RetrofitClient.setGimnasioSlug(slugPorVerificar)
                val response = api.verificarCorreo(VerificarCorreoRequest(correo, codigo.trim()))
                val sesion = response.body()
                if (response.isSuccessful && sesion != null) {
                    RetrofitClient.setGimnasioSlug(slugPorVerificar, recordar = true)
                    userEmail = sesion.email ?: correo
                    userRole = sesion.rol.orEmpty()
                    userId = sesion.id.orEmpty()
                    entrar(SesionGuardada(token = sesion.token.orEmpty(), email = userEmail, role = userRole, userId = userId))
                    correoPorVerificar = null
                    loginSuccess = true
                } else {
                    errorMessage = mensajeDeError(response.errorBody()?.string())
                        ?: "No se pudo confirmar el código (${response.code()})."
                }
            } catch (e: Exception) {
                errorMessage = mensajeSinConexion(e)
            } finally {
                isLoading = false
            }
        }
    }

    fun reenviarCodigo() {
        val correo = correoPorVerificar ?: return
        viewModelScope.launch {
            errorMessage = null
            try {
                RetrofitClient.setGimnasioSlug(slugPorVerificar)
                val response = api.reenviarCodigo(PasswordRecoveryRequest(email = correo))
                if (response.isSuccessful) {
                    avisoVerificacion = "Te enviamos un código nuevo. El anterior ya no sirve."
                } else {
                    errorMessage = mensajeDeError(response.errorBody()?.string())
                        ?: "No se pudo reenviar el código (${response.code()})."
                }
            } catch (e: Exception) {
                errorMessage = mensajeSinConexion(e)
            }
        }
    }

    fun cancelarVerificacion() {
        correoPorVerificar = null
        avisoVerificacion = null
        errorMessage = null
    }

    fun cambiarClaveTemporal(nueva: String, onExito: () -> Unit) {
        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            try {
                val response = api.cambiarPassword(
                    CambiarPasswordRequest(passwordActual = claveTemporal, passwordNueva = nueva)
                )
                val sesion = response.body()
                if (response.isSuccessful && sesion != null) {
                    entrar(SesionGuardada(token = sesion.token.orEmpty(), email = userEmail, role = userRole, userId = userId))
                    claveTemporal = ""
                    requiereCambioClave = false
                    onExito()
                    loginSuccess = true
                } else {
                    errorMessage = mensajeDeError(response.errorBody()?.string())
                        ?: "No se pudo cambiar la contraseña."
                }
            } catch (e: Exception) {
                errorMessage = mensajeSinConexion(e)
            } finally {
                isLoading = false
            }
        }
    }

    fun cancelarCambioClave() {
        claveTemporal = ""
        requiereCambioClave = false
        RetrofitClient.setAuthToken(null)
    }

    fun solicitarRecuperacion(email: String, gimnasioSlug: String) {
        viewModelScope.launch {
            isLoading = true
            errorMessage = null
            recoveryMessage = null
            if (gimnasioSlug.isBlank()) {
                errorMessage = "Escribe primero el código de tu gimnasio."
                isLoading = false
                return@launch
            }

            try {
                RetrofitClient.setGimnasioSlug(gimnasioSlug)
                val response = api.solicitarRestablecimiento(
                    PasswordRecoveryRequest(email = email.trim())
                )

                if (response.isSuccessful) {
                    // La API responde igual exista o no la cuenta, para no revelar correos.
                    recoveryMessage = "Si el correo está registrado, te llegará un enlace para crear una contraseña nueva."
                } else {
                    errorMessage = mensajeDeError(response.errorBody()?.string())
                        ?: "No se pudo enviar el enlace de recuperación (${response.code()})."
                }
            } catch (e: Exception) {
                errorMessage = mensajeSinConexion(e)
            } finally {
                isLoading = false
            }
        }
    }

    fun limpiarEstado() {
        loginSuccess = false
        errorMessage = null
        recoveryMessage = null
        credencialesRechazadas = false
    }
}

private const val ESPERA_MAXIMA_MS = 5 * 60_000L
private const val INTENTO_MS = 10_000L
private const val PAUSA_MS = 3_000L
private const val CORTE_MS = 1_500L
private const val SIN_INTERNET = "No hay conexión a internet. Revisa tu conexión."

private fun tieneInternet(contexto: Context): Boolean {
    val sistema = contexto.getSystemService(ConnectivityManager::class.java) ?: return true
    val red = sistema.activeNetwork ?: return false
    return sistema.getNetworkCapabilities(red)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}
