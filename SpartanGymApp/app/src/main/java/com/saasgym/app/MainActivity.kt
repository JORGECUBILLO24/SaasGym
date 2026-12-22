package com.saasgym.app

import android.os.Bundle
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import com.saasgym.app.ui.screen.PantallaEntrenador
import com.saasgym.app.ui.screen.PantallaInicio
import com.saasgym.app.ui.screen.PantallaUsuario
import com.saasgym.app.ui.screen.PantallaEntrenar
import com.saasgym.app.ui.screen.MensajeriaScreen
import com.saasgym.app.ui.screen.RutinasSinConexion
import com.saasgym.app.ui.screen.alSalirDeEntrenar
import com.saasgym.app.ui.screen.quedoSinSesion
import com.saasgym.app.ui.theme.SaasGymAppTheme
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.network.SessionStore
import com.saasgym.app.network.SesionGuardada
import com.saasgym.app.network.AppConfigResponse
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import android.widget.Toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch

class MainActivity : FragmentActivity() {
    override fun onStart() {
        super.onStart()
        DatosLocales.de(this).alMostrar()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val sesionGuardada = SessionStore.cargar(applicationContext)
        sesionGuardada?.let {
            RetrofitClient.setAuthToken(it.token)
        }
        // Íconos de la barra de estado según el modo del teléfono (claro u oscuro).
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.auto(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
        )
        val lifecycle = lifecycle

        setContent {
            val configuracionLocal = remember {
                getSharedPreferences("gym_branding", MODE_PRIVATE)
            }
            val nombreGimnasioGuardado = remember {
                configuracionLocal.getString("gym_name", "SaasGym")?.trim().takeUnless { it.isNullOrBlank() } ?: "SaasGym"
            }
            val nombreAppGuardado = remember {
                configuracionLocal.getString("app_name", null)?.trim().takeUnless { it.isNullOrBlank() } ?: nombreGimnasioGuardado
            }
            val appConfigInicial = remember(configuracionLocal, nombreGimnasioGuardado, nombreAppGuardado) {
                AppConfigResponse(
                    gymName = nombreGimnasioGuardado,
                    appName = nombreAppGuardado,
                    appLogo = configuracionLocal.getString("app_logo", null),
                    appLogoNombre = configuracionLocal.getString("app_logo_nombre", null),
                    logoPrincipal = configuracionLocal.getString("logo_principal", null),
                    logoPrincipalNombre = configuracionLocal.getString("logo_principal_nombre", null),
                    logoAcceso = configuracionLocal.getString("logo_acceso", null),
                    logoAccesoNombre = configuracionLocal.getString("logo_acceso_nombre", null),
                    fondoLogin = configuracionLocal.getString("fondo_login", null),
                    accentColor = configuracionLocal.getString("accent_color", null),
                    accentSoftColor = configuracionLocal.getString("accent_soft_color", null)
                )
            }
            var accentColor by remember {
                mutableStateOf(colorFromHex(configuracionLocal.getString("accent_color", null)))
            }
            var accentSoftColor by remember {
                mutableStateOf(colorOpcional(configuracionLocal.getString("accent_soft_color", null)))
            }
            var appConfig by remember { mutableStateOf(appConfigInicial) }
            var mensajesNoLeidos by remember { mutableIntStateOf(0) }

            LaunchedEffect(lifecycle) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) {
                        try {
                            val response = RetrofitClient.apiService.contarMensajesNoLeidos()
                            if (response.isSuccessful) mensajesNoLeidos = response.body()?.total?.toInt() ?: 0
                        } catch (_: Exception) {
                            // Mantiene el último contador mientras la API despierta.
                        }
                        delay(30_000L)
                    }
                }
            }

            LaunchedEffect(lifecycle) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) {
                    try {
                        val response = RetrofitClient.apiService.obtenerConfiguracion()
                        val config = response.body()
                        if (response.isSuccessful && config != null) {
                            val nombreRemoto = config.gymName?.trim()?.takeIf { it.isNotEmpty() }
                            val nombreAppRemoto = config.appName?.trim()?.takeIf { it.isNotEmpty() }
                            if (nombreRemoto != null) {
                                configuracionLocal.edit().putString("gym_name", nombreRemoto).apply()
                            }
                            val nombreVisible = nombreAppRemoto ?: nombreRemoto ?: nombreAppGuardado
                            val configuracionActualizada = config.copy(
                                gymName = nombreRemoto ?: nombreGimnasioGuardado,
                                appName = nombreVisible
                            )
                            configuracionLocal.edit()
                                .putString("gym_name", configuracionActualizada.gymName)
                                .putString("app_name", configuracionActualizada.appName)
                                .putString("app_logo", configuracionActualizada.appLogo)
                                .putString("app_logo_nombre", configuracionActualizada.appLogoNombre)
                                .putString("logo_principal", configuracionActualizada.logoPrincipal)
                                .putString("logo_principal_nombre", configuracionActualizada.logoPrincipalNombre)
                                .putString("logo_acceso", configuracionActualizada.logoAcceso)
                                .putString("logo_acceso_nombre", configuracionActualizada.logoAccesoNombre)
                                .putString("fondo_login", configuracionActualizada.fondoLogin)
                                .putString("accent_color", configuracionActualizada.accentColor)
                                .putString("accent_soft_color", configuracionActualizada.accentSoftColor)
                                .apply()
                            appConfig = configuracionActualizada
                            config.accentColor?.takeIf { it.isNotBlank() }?.let { accentColor = colorFromHex(it) }
                            accentSoftColor = colorOpcional(config.accentSoftColor)
                        }
                    } catch (_: Exception) {
                        // Mantiene el nombre guardado para que la app siga identificada sin red.
                    }
                        delay(30_000L)
                    }
                }
            }

            SaasGymAppTheme(accentColor = accentColor, accentSoftColor = accentSoftColor) {
                SaasGymNavigation(
                    appConfig = appConfig,
                    sesionGuardada = sesionGuardada,
                    mensajesNoLeidos = mensajesNoLeidos,
                    onMensajesLeidos = { mensajesNoLeidos = it }
                )
            }
        }
    }
}

/** Color de la paleta solo si llega un hexadecimal válido; si no, el tema lo calcula. */
private fun colorOpcional(hex: String?): Color? {
    val limpio = hex?.trim()?.removePrefix("#")?.takeIf { Regex("[0-9a-fA-F]{6}").matches(it) } ?: return null
    return Color(("ff$limpio").toLong(16))
}

/** El acento de la web; si no es un hexadecimal válido de 6 dígitos, el rojo por defecto. */
private fun colorFromHex(hex: String?): Color = colorOpcional(hex) ?: Color(0xFFE10613)

@Composable
fun SaasGymNavigation(
    appConfig: AppConfigResponse = AppConfigResponse(),
    sesionGuardada: SesionGuardada? = null,
    mensajesNoLeidos: Int = 0,
    onMensajesLeidos: (Int) -> Unit = {}
) {
    var pantallaActual by rememberSaveable {
        mutableStateOf(
            when {
                sesionGuardada?.role?.contains("ENTRENADOR", ignoreCase = true) == true -> "entrenador"
                sesionGuardada != null -> "usuario"
                else -> "inicio"
            }
        )
    }
    var usuarioActual by rememberSaveable { mutableStateOf(sesionGuardada?.email.orEmpty()) }
    var rolActual by rememberSaveable { mutableStateOf(sesionGuardada?.role.orEmpty()) }
    var usuarioIdActual by rememberSaveable { mutableStateOf(sesionGuardada?.userId.orEmpty()) }
    var rutinaEntrenar by rememberSaveable { mutableStateOf("") }
    var entrenaSinConexion by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    // Ir a entrenar y volver deja cada pantalla como estaba.
    val estados = rememberSaveableStateHolder()

    fun volverAlInicio() {
        listOf("usuario", "entrenador", "entrenar", "sin_conexion").forEach(estados::removeState)
        pantallaActual = "inicio"
        entrenaSinConexion = false
        usuarioActual = ""
        rolActual = ""
        usuarioIdActual = ""
    }

    // Antes de dibujar nada: la pantalla restaurada no llega a verse.
    val sinSesion = remember { quedoSinSesion(sesionGuardada != null, SessionStore.cuentaSinConexion(context) != null, pantallaActual).also { if (it) volverAlInicio() } }

    fun cerrarSesion() {
        DatosLocales.de(context).cerrarSesion()
        volverAlInicio()
    }

    fun avisarSesionExpirada() = Toast.makeText(context, RetrofitClient.avisoDeCierre, Toast.LENGTH_LONG).show()

    LaunchedEffect(sinSesion) { if (sinSesion) avisarSesionExpirada() }

    // La API rechazó el token (venció o se cerraron las sesiones desde otro lado): de vuelta al
    // inicio de sesión con un aviso, en vez de dejar la pantalla llena de errores.
    val sesionExpirada by RetrofitClient.sesionExpirada.collectAsState()
    var sesionExpiradaAtendida by rememberSaveable { mutableIntStateOf(RetrofitClient.sesionExpirada.value) }
    LaunchedEffect(sesionExpirada) {
        if (sesionExpirada != sesionExpiradaAtendida) {
            sesionExpiradaAtendida = sesionExpirada
            if (DatosLocales.de(context).cerrando) {
                // Venció a mitad de «Subir y cerrar»: ya no se puede subir más, pero el socio pidió cerrar.
                cerrarSesion()
            } else if (quedoSinSesion(haySesion = false, SessionStore.cuentaSinConexion(context) != null, pantallaActual)) {
                // Vencer no es cerrar sesión: lo guardado en el celular se queda.
                volverAlInicio()
                avisarSesionExpirada()
            }
        }
    }

    Crossfade(targetState = pantallaActual, animationSpec = tween(150), label = "Cambio de sesión") { pantalla ->
    estados.SaveableStateProvider(pantalla) {
    when (pantalla) {
        // El login va sobre la foto del gimnasio con un velo oscuro: se ve igual en modo claro.
        "inicio" -> com.saasgym.app.ui.theme.SiempreOscuro { PantallaInicio(
            appConfig = appConfig,
            onLoginSuccess = { usuario, rol, usuarioId ->
                usuarioActual = usuario
                rolActual = rol
                usuarioIdActual = usuarioId

                pantallaActual = when {
                    rol.contains("ENTRENADOR", ignoreCase = true) -> "entrenador"
                    rol.contains("TRAINER", ignoreCase = true) -> "entrenador"
                    rol.contains("PERSONAL", ignoreCase = true) -> "entrenador"
                    else -> "usuario"
                }
            },
            onEntrenarSinConexion = if (rutinasGuardadas().isEmpty()) null else { { pantallaActual = "sin_conexion" } }
        ) }

        "sin_conexion" -> RutinasSinConexion(
            rutinas = rutinasGuardadas(),
            onEntrenar = { rutinaEntrenar = it; entrenaSinConexion = true; pantallaActual = "entrenar" },
            onVolver = ::volverAlInicio
        )

        "entrenar" -> SessionStore.ultimaCuenta(context)?.let { cuenta ->
            PantallaEntrenar(cuenta, rutinaEntrenar, onSalir = {
                val destino = alSalirDeEntrenar(SessionStore.cargar(context) != null, entrenaSinConexion)
                if (destino == "inicio") { volverAlInicio(); avisarSesionExpirada() } else pantallaActual = destino
            })
        }

        "usuario" -> PantallaUsuario(
            usuario = usuarioActual.ifBlank { "Socio" },
            socioId = usuarioIdActual,
            appConfig = appConfig,
            onCerrarSesion = ::cerrarSesion,
            onEntrenar = { rutinaEntrenar = it; entrenaSinConexion = false; pantallaActual = "entrenar" },
            onAbrirMensajes = { pantallaActual = "mensajeria" },
            mensajesNoLeidos = mensajesNoLeidos
        )

        "entrenador" -> PantallaEntrenador(
            usuario = usuarioActual.ifBlank { "Entrenador" },
            appConfig = appConfig,
            onCerrarSesion = ::cerrarSesion,
            onAbrirMensajes = { pantallaActual = "mensajeria" },
            mensajesNoLeidos = mensajesNoLeidos
        )
        "mensajeria" -> MensajeriaScreen(
            esEntrenador = rolActual.contains("ENTRENADOR", ignoreCase = true),
            onLeidos = onMensajesLeidos,
            onVolver = {
                pantallaActual = if (rolActual.contains("ENTRENADOR", ignoreCase = true)) "entrenador" else "usuario"
            }
        )
    }
    }
    }
}

/** Las rutinas de la última cuenta que siguen en el celular; vacía mientras se leen, si no hay o sin servicio. */
@Composable
private fun rutinasGuardadas(): List<RutinaResumenResponse> {
    val context = LocalContext.current
    // Se vuelve a mirar si al intentar entrar resulta que el gimnasio se quedó sin servicio.
    val rechazos by RetrofitClient.sesionExpirada.collectAsState()
    val rutinas by produceState(emptyList<RutinaResumenResponse>(), rechazos) {
        val cuenta = SessionStore.cuentaSinConexion(context)
        if (cuenta == null) { value = emptyList(); return@produceState }
        DatosLocales.de(context).repositorio.observar(cuenta).catch { }.collect { datos ->
            value = datos.rutinas.filter { !it.id.isNullOrBlank() && !it.ejercicios.isNullOrEmpty() }
        }
    }
    return rutinas
}
