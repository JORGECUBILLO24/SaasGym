package com.saasgym.app.ui.screen

import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saasgym.app.R
import com.saasgym.app.ui.components.escalaAlPresionar
import com.saasgym.app.util.CredencialesBiometricasStore
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.viewmodel.LoginViewModel
import javax.crypto.Cipher

private enum class AccionHuella { NINGUNA, INICIAR_SESION, GUARDAR_CREDENCIALES }

@Composable
fun PantallaInicio(
    appConfig: AppConfigResponse = AppConfigResponse(),
    onLoginSuccess: (String, String, String) -> Unit,
    loginViewModel: LoginViewModel = viewModel()
) {
    val context = LocalContext.current
    val scrollLogin = rememberScrollState()
    val reducirMovimiento = movimientoReducido()

    var correo by remember { mutableStateOf("") }
    // El último gimnasio con el que se entró: casi nadie cambia de gimnasio entre sesiones.
    var gimnasioSlug by remember { mutableStateOf(com.saasgym.app.network.RetrofitClient.gimnasioActual()) }
    var contrasena by remember { mutableStateOf("") }
    var passwordVisible by remember { mutableStateOf(false) }
    var mostrarRecuperacion by remember { mutableStateOf(false) }
    var correoRecuperacion by remember { mutableStateOf("") }
    var mostrarDialogoHuella by remember { mutableStateOf(false) }
    var accionHuella by remember { mutableStateOf(AccionHuella.NINGUNA) }
    var loginPorHuella by remember { mutableStateOf(false) }
    var huellaConfigurada by remember { mutableStateOf(CredencialesBiometricasStore.disponibles(context)) }

    val acentoMarca = MaterialTheme.colorScheme.primary
    val darkCardBg = Color(0xED1B1B22)
    val fieldBackground = Color(0xFF222226)
    val fieldBorder = Color(0xFF3A3A3F)
    val textLabel = Color(0xFFE0E0E0)
    val textPlaceholder = Color(0xFFA6A6A6)
    val actividad = context as? FragmentActivity
    val huellaDisponible = remember(context) {
        context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_FINGERPRINT) &&
                BiometricManager.from(context).canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG) ==
                BiometricManager.BIOMETRIC_SUCCESS
    }
    val loginInteractionSource = remember { MutableInteractionSource() }
    val huellaInteractionSource = remember { MutableInteractionSource() }

    fun completarAcceso() {
        mostrarDialogoHuella = false
        Toast.makeText(context, "Bienvenido", Toast.LENGTH_SHORT).show()
        onLoginSuccess(
            loginViewModel.userEmail.ifBlank { correo },
            loginViewModel.userRole,
            loginViewModel.userId
        )
        loginPorHuella = false
        loginViewModel.limpiarEstado()
    }

    fun mostrarPromptHuella(cipher: Cipher, titulo: String, subtitulo: String, onAutenticado: (Cipher) -> Unit) {
        val host = actividad
        if (host == null) {
            accionHuella = AccionHuella.NINGUNA
            Toast.makeText(context, "La huella no está disponible en esta pantalla.", Toast.LENGTH_SHORT).show()
            if (loginViewModel.loginSuccess) completarAcceso()
            return
        }

        val prompt = BiometricPrompt(
            host,
            ContextCompat.getMainExecutor(context),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    val cipherAutenticado = result.cryptoObject?.cipher
                    if (cipherAutenticado == null) {
                        accionHuella = AccionHuella.NINGUNA
                        Toast.makeText(context, "No se pudo abrir el acceso seguro.", Toast.LENGTH_SHORT).show()
                        if (loginViewModel.loginSuccess) completarAcceso()
                    } else {
                        onAutenticado(cipherAutenticado)
                    }
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    val accionCancelada = accionHuella
                    accionHuella = AccionHuella.NINGUNA
                    if (accionCancelada == AccionHuella.GUARDAR_CREDENCIALES) {
                        Toast.makeText(context, "Puedes activar la huella más tarde.", Toast.LENGTH_SHORT).show()
                        completarAcceso()
                    } else if (accionCancelada == AccionHuella.INICIAR_SESION &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_USER_CANCELED
                    ) {
                        Toast.makeText(context, errString, Toast.LENGTH_SHORT).show()
                    }
                }
            }
        )
        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle(titulo)
            .setSubtitle(subtitulo)
            .setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            .setNegativeButtonText("Cancelar")
            .setConfirmationRequired(false)
            .build()
        runCatching {
            prompt.authenticate(promptInfo, BiometricPrompt.CryptoObject(cipher))
        }.onFailure { error ->
            accionHuella = AccionHuella.NINGUNA
            Toast.makeText(context, error.message ?: "No se pudo iniciar la huella.", Toast.LENGTH_SHORT).show()
            if (loginViewModel.loginSuccess) completarAcceso()
        }
    }

    if (loginViewModel.requiereCambioClave) {
        DialogoClaveTemporal(
            cargando = loginViewModel.isLoading,
            errorServidor = loginViewModel.errorMessage,
            onConfirmar = { nueva -> loginViewModel.cambiarClaveTemporal(nueva) { contrasena = nueva } },
            onCancelar = { loginViewModel.cancelarCambioClave() }
        )
    }

    LaunchedEffect(loginViewModel.loginSuccess) {
        if (loginViewModel.loginSuccess) {
            val correoAutenticado = loginViewModel.userEmail.ifBlank { correo }
            if (loginPorHuella || (huellaConfigurada && CredencialesBiometricasStore.correspondenA(context, correoAutenticado))) {
                completarAcceso()
            } else {
                if (huellaConfigurada) {
                    CredencialesBiometricasStore.borrar(context)
                    huellaConfigurada = false
                }
                if (huellaDisponible && actividad != null) {
                    mostrarDialogoHuella = true
                } else {
                    completarAcceso()
                }
            }
        }
    }

    // Los errores se muestran dentro de la tarjeta; aquí solo se limpia la huella si la
    // contraseña guardada ya no sirve (se cambió desde otro lado).
    LaunchedEffect(loginViewModel.credencialesRechazadas) {
        if (loginViewModel.credencialesRechazadas && loginPorHuella) {
            CredencialesBiometricasStore.borrar(context)
            huellaConfigurada = false
            loginPorHuella = false
            Toast.makeText(context, "Tu contraseña cambió. Inicia sesión y vuelve a activar la huella.", Toast.LENGTH_LONG).show()
        }
    }

    if (mostrarDialogoHuella) {
        AlertDialog(
            onDismissRequest = {
                mostrarDialogoHuella = false
                completarAcceso()
            },
            icon = {
                Icon(Icons.Outlined.Fingerprint, contentDescription = null, tint = acentoMarca, modifier = Modifier.size(28.dp))
            },
            title = { Text("Acceso con huella", color = Color.White, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "¿Quieres proteger este acceso en este dispositivo? La contraseña se guarda cifrada y solo se abre después de confirmar tu huella.",
                    color = textPlaceholder
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cipher = runCatching { CredencialesBiometricasStore.prepararCifrado() }.getOrElse {
                            Toast.makeText(context, "No se pudo preparar el acceso seguro.", Toast.LENGTH_SHORT).show()
                            completarAcceso()
                            return@Button
                        }
                        accionHuella = AccionHuella.GUARDAR_CREDENCIALES
                        mostrarPromptHuella(
                            cipher,
                            "Activar acceso con huella",
                            "Confirma para cifrar tus credenciales en este dispositivo"
                        ) { cipherAutenticado ->
                            runCatching {
                                CredencialesBiometricasStore.guardar(
                                    context, cipherAutenticado, correo, contrasena, gimnasioSlug
                                )
                                huellaConfigurada = true
                            }.onFailure {
                                Toast.makeText(context, "No se pudo guardar el acceso biométrico.", Toast.LENGTH_SHORT).show()
                            }
                            accionHuella = AccionHuella.NINGUNA
                            completarAcceso()
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = acentoMarca)
                ) { Text("Activar") }
            },
            dismissButton = {
                TextButton(onClick = {
                    mostrarDialogoHuella = false
                    completarAcceso()
                }) { Text("Ahora no", color = textPlaceholder) }
            },
            containerColor = Color(0xFF1B1B1F),
            shape = RoundedCornerShape(16.dp)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        ImagenMarca(
            source = appConfig.fondoLogin,
            fallbackResource = R.drawable.fondo_login,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = 1.12f
                scaleY = 1.12f
                translationY = if (reducirMovimiento) 0f else (scrollLogin.value * 0.22f).coerceAtMost(70f)
            }
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(
                        listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.32f), Color(0xF50A0A0D))
                    )
                )
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding(),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 440.dp)
                    .fillMaxWidth()
                    .verticalScroll(scrollLogin)
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {

            MarcaAplicacion(
                appConfig = appConfig,
                alturaLogo = 148.dp,
                mostrarNombre = false,
                modifier = Modifier.fillMaxWidth(0.9f)
            )

            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Iniciar sesión",
                color = Color.White,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Bienvenido a ${appConfig.nombreVisibleApp()}",
                color = textPlaceholder,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp, bottom = 18.dp)
            )

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = darkCardBg,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    loginViewModel.errorMessage?.takeIf { !loginViewModel.requiereCambioClave }?.let { message ->
                        Surface(
                            color = Color(0xFF2A1215),
                            border = BorderStroke(1.dp, Color(0xFFFFB4AB).copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                message,
                                color = Color(0xFFFFB4AB),
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                    CampoInicio(
                        label = "Código del gimnasio",
                        value = gimnasioSlug,
                        onValueChange = { gimnasioSlug = it.replace(" ", "-").lowercase() },
                        placeholder = "Ej. spartan-gym",
                        fieldBackground = fieldBackground,
                        fieldBorder = fieldBorder,
                        acentoMarca = acentoMarca,
                        textLabel = textLabel,
                        textPlaceholder = textPlaceholder,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            autoCorrectEnabled = false,
                            imeAction = ImeAction.Next
                        ),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Business,
                                contentDescription = null,
                                tint = textPlaceholder,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    )
                    CampoInicio(
                        label = "Correo electrónico",
                        value = correo,
                        onValueChange = { correo = it },
                        placeholder = "Ingresa tu correo",
                        fieldBackground = fieldBackground,
                        fieldBorder = fieldBorder,
                        acentoMarca = acentoMarca,
                        textLabel = textLabel,
                        textPlaceholder = textPlaceholder,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = null,
                                tint = textPlaceholder,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    )

                    CampoInicio(
                        label = "Contraseña",
                        value = contrasena,
                        onValueChange = { contrasena = it },
                        placeholder = "Ingresa tu contraseña",
                        fieldBackground = fieldBackground,
                        fieldBorder = fieldBorder,
                        acentoMarca = acentoMarca,
                        textLabel = textLabel,
                        textPlaceholder = textPlaceholder,
                        isPassword = !passwordVisible,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            if (!loginViewModel.isLoading) {
                                loginPorHuella = false
                                loginViewModel.iniciarSesion(correo, contrasena, gimnasioSlug)
                            }
                        }),
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Lock,
                                contentDescription = null,
                                tint = textPlaceholder,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(
                                    imageVector = if (passwordVisible) {
                                        Icons.Outlined.Visibility
                                    } else {
                                        Icons.Outlined.VisibilityOff
                                    },
                                    contentDescription = if (passwordVisible) "Ocultar contraseña" else "Mostrar contraseña",
                                    tint = textPlaceholder
                                )
                            }
                        }
                    )

                    TextButton(
                        onClick = {
                            mostrarRecuperacion = !mostrarRecuperacion
                            if (correoRecuperacion.isBlank()) {
                                correoRecuperacion = correo
                            }
                        },
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Text(
                            text = "Recuperar contraseña",
                            color = acentoMarca,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    AnimatedVisibility(visible = mostrarRecuperacion, enter = fadeIn(tween(150)), exit = fadeOut(tween(100))) {
                        val usaCorreoLogin = correo.trim().isNotBlank()

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF101010),
                            border = BorderStroke(1.dp, acentoMarca.copy(alpha = 0.35f))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "¿Has olvidado la contraseña?",
                                    color = Color.White,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Black,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text(
                                    text = if (usaCorreoLogin) {
                                        "Enviaremos un enlace seguro al correo que escribiste para iniciar sesión."
                                    } else {
                                        "Escribe el correo registrado para recibir el enlace seguro."
                                    },
                                    color = Color(0xFFBDBDBD),
                                    fontSize = 12.sp,
                                    lineHeight = 18.sp,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                if (!usaCorreoLogin) {
                                    CampoInicio(
                                        label = "Correo registrado",
                                        value = correoRecuperacion,
                                        onValueChange = { correoRecuperacion = it },
                                        placeholder = "correo@ejemplo.com",
                                        fieldBackground = fieldBackground,
                                        fieldBorder = fieldBorder,
                                        acentoMarca = acentoMarca,
                                        textLabel = textLabel,
                                        textPlaceholder = textPlaceholder,
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Outlined.Email,
                                                contentDescription = null,
                                                tint = textPlaceholder,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    )
                                }

                                loginViewModel.recoveryMessage?.let { mensaje ->
                                    Surface(
                                        color = Color(0xFF0B2A17),
                                        border = BorderStroke(1.dp, Color(0xFF22C55E).copy(alpha = 0.35f)),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = mensaje,
                                            color = Color(0xFF86EFAC),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        val emailParaEnviar = correo.trim().ifBlank { correoRecuperacion.trim() }
                                        if (emailParaEnviar.isBlank()) {
                                            Toast.makeText(context, "Ingresa tu correo registrado", Toast.LENGTH_SHORT).show()
                                        } else {
                                            loginViewModel.solicitarRecuperacion(emailParaEnviar, gimnasioSlug)
                                        }
                                    },
                                    enabled = !loginViewModel.isLoading,
                                    modifier = Modifier.fillMaxWidth(),
                                    border = BorderStroke(1.dp, acentoMarca),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = if (loginViewModel.isLoading) "Enviando…" else "Enviar enlace",
                                        color = Color.White,
                                        fontWeight = FontWeight.Black
                                    )
                                }
                            }
                        }
                    }

                    Button(
                        onClick = {
                            loginPorHuella = false
                            loginViewModel.iniciarSesion(
                                email = correo,
                                pass = contrasena,
                                gimnasioSlug = gimnasioSlug
                            )
                        },
                        enabled = !loginViewModel.isLoading,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .escalaAlPresionar(loginInteractionSource),
                        interactionSource = loginInteractionSource,
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = acentoMarca)
                    ) {
                        if (loginViewModel.isLoading) {
                            CircularProgressIndicator(
                                color = Color.White,
                                modifier = Modifier.size(22.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Text(
                                text = "Iniciar sesión",
                                color = Color.White,
                                fontWeight = FontWeight.Black,
                                fontSize = 16.sp
                            )
                        }
                    }

                    if (huellaConfigurada && huellaDisponible) {
                        OutlinedButton(
                            onClick = {
                                val cipher = runCatching { CredencialesBiometricasStore.prepararDescifrado(context) }.getOrElse {
                                    CredencialesBiometricasStore.borrar(context)
                                    huellaConfigurada = false
                                    Toast.makeText(context, "Vuelve a iniciar sesión para activar la huella.", Toast.LENGTH_LONG).show()
                                    return@OutlinedButton
                                }
                                accionHuella = AccionHuella.INICIAR_SESION
                                mostrarPromptHuella(
                                    cipher,
                                    "Iniciar con huella",
                                    "Confirma tu identidad para acceder a ${appConfig.nombreVisibleApp()}"
                                ) { cipherAutenticado ->
                                    runCatching {
                                        val credenciales = CredencialesBiometricasStore.leer(context, cipherAutenticado)
                                        correo = credenciales.correo
                                        contrasena = credenciales.contrasena
                                        gimnasioSlug = credenciales.gimnasioSlug
                                        loginPorHuella = true
                                        accionHuella = AccionHuella.NINGUNA
                                        loginViewModel.iniciarSesion(
                                            credenciales.correo,
                                            credenciales.contrasena,
                                            credenciales.gimnasioSlug
                                        )
                                    }.onFailure {
                                        CredencialesBiometricasStore.borrar(context)
                                        huellaConfigurada = false
                                        accionHuella = AccionHuella.NINGUNA
                                        Toast.makeText(context, "Vuelve a iniciar sesión y activa la huella otra vez.", Toast.LENGTH_LONG).show()
                                    }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .escalaAlPresionar(huellaInteractionSource),
                            interactionSource = huellaInteractionSource,
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Icon(Icons.Outlined.Fingerprint, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Continuar con huella", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

                Spacer(modifier = Modifier.height(4.dp))
            }
        }
    }
}

@Composable
private fun CampoInicio(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    fieldBackground: Color,
    fieldBorder: Color,
    acentoMarca: Color,
    textLabel: Color,
    textPlaceholder: Color,
    isPassword: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null
) {
    Column {
        Text(
            text = label,
            color = textLabel,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(bottom = 6.dp)
        )

        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            placeholder = {
                Text(
                    text = placeholder,
                    color = textPlaceholder,
                    fontSize = 14.sp
                )
            },
            leadingIcon = leadingIcon,
            trailingIcon = trailingIcon,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            // heightIn y no una altura fija: con la letra grande del sistema el texto se cortaba.
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = fieldBackground,
                unfocusedContainerColor = fieldBackground,
                focusedBorderColor = acentoMarca,
                unfocusedBorderColor = fieldBorder,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = acentoMarca
            ),
            visualTransformation = if (isPassword) {
                PasswordVisualTransformation()
            } else {
                VisualTransformation.None
            },
            singleLine = true
        )
    }
}

/** Primer inicio con la contraseña temporal que puso administración (HU-05). */
@Composable
private fun DialogoClaveTemporal(
    cargando: Boolean,
    errorServidor: String?,
    onConfirmar: (String) -> Unit,
    onCancelar: () -> Unit
) {
    var nueva by remember { mutableStateOf("") }
    var confirmacion by remember { mutableStateOf("") }
    var errorLocal by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!cargando) onCancelar() },
        title = { Text("Crea tu contraseña") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Entraste con una contraseña temporal. Elige una nueva para continuar.")
                OutlinedTextField(
                    value = nueva,
                    onValueChange = { nueva = it; errorLocal = null },
                    label = { Text("Nueva contraseña") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                OutlinedTextField(
                    value = confirmacion,
                    onValueChange = { confirmacion = it; errorLocal = null },
                    label = { Text("Confirmar contraseña") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
                )
                (errorLocal ?: errorServidor)?.let {
                    Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !cargando,
                onClick = {
                    errorLocal = when {
                        nueva.length < 8 -> "Usa al menos 8 caracteres."
                        nueva.toByteArray(Charsets.UTF_8).size > 72 -> "Usa hasta 72 caracteres."
                        nueva != confirmacion -> "Las contraseñas no coinciden."
                        else -> null
                    }
                    if (errorLocal == null) onConfirmar(nueva)
                }
            ) { Text(if (cargando) "Guardando..." else "Guardar") }
        },
        dismissButton = {
            TextButton(enabled = !cargando, onClick = onCancelar) { Text("Cancelar") }
        }
    )
}
