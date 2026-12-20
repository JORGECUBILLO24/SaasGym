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
import com.saasgym.app.network.SessionStore
import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.network.VerificarCorreoRequest
import com.saasgym.app.network.mensajeDeError
import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.launch

class LoginViewModel(application: Application) : AndroidViewModel(application) {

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

    fun iniciarSesion(email: String, pass: String, gimnasioSlug: String) {
        viewModelScope.launch {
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
                RetrofitClient.setGimnasioSlug(gimnasioSlug)
                val response = RetrofitClient.apiService.login(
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
                    SessionStore.guardar(
                        getApplication(),
                        SesionGuardada(
                            token = authResponse.token.orEmpty(),
                            email = userEmail,
                            role = userRole,
                            userId = userId
                        )
                    )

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
        viewModelScope.launch {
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
                RetrofitClient.setGimnasioSlug(gimnasioSlug)
                val response = RetrofitClient.apiService.loginGoogle(GoogleLoginRequest(idToken))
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
                    RetrofitClient.setAuthToken(sesion.token)
                    SessionStore.guardar(
                        getApplication(),
                        SesionGuardada(token = sesion.token.orEmpty(), email = userEmail, role = userRole, userId = userId)
                    )
                    loginSuccess = true
                } else {
                    errorMessage = mensajeDeError(response.errorBody()?.string())
                        ?: "No se pudo entrar con Google (${response.code()})."
                }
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
                val response = RetrofitClient.apiService.verificarCorreo(VerificarCorreoRequest(correo, codigo.trim()))
                val sesion = response.body()
                if (response.isSuccessful && sesion != null) {
                    RetrofitClient.setGimnasioSlug(slugPorVerificar, recordar = true)
                    userEmail = sesion.email ?: correo
                    userRole = sesion.rol.orEmpty()
                    userId = sesion.id.orEmpty()
                    RetrofitClient.setAuthToken(sesion.token)
                    SessionStore.guardar(
                        getApplication(),
                        SesionGuardada(token = sesion.token.orEmpty(), email = userEmail, role = userRole, userId = userId)
                    )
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
                val response = RetrofitClient.apiService.reenviarCodigo(PasswordRecoveryRequest(email = correo))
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
                val response = RetrofitClient.apiService.cambiarPassword(
                    CambiarPasswordRequest(passwordActual = claveTemporal, passwordNueva = nueva)
                )
                val sesion = response.body()
                if (response.isSuccessful && sesion != null) {
                    RetrofitClient.setAuthToken(sesion.token)
                    SessionStore.guardar(
                        getApplication(),
                        SesionGuardada(
                            token = sesion.token.orEmpty(),
                            email = userEmail,
                            role = userRole,
                            userId = userId
                        )
                    )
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

            try {
                RetrofitClient.setGimnasioSlug(gimnasioSlug)
                val response = RetrofitClient.apiService.solicitarRestablecimiento(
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

private fun mensajeSinConexion(e: Exception): String =
    when (e) {
        is java.net.SocketTimeoutException ->
            "El servidor está tardando en responder (puede estar iniciando). Espera un momento e inténtalo de nuevo."
        is java.io.IOException ->
            "No se pudo conectar con el servidor. Revisa tu conexión a internet."
        else -> "Ocurrió un error inesperado. Inténtalo de nuevo."
    }
