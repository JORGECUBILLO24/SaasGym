package com.saasgym.app.ui.screen

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.R
import com.saasgym.app.network.AppConfigResponse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val INTENTOS_IMAGEN = 40
private const val PAUSA_IMAGEN_MS = 5_000L

@Composable
internal fun ImagenMarca(
    source: String?,
    /** Imagen de la API que se usa si el gimnasio no configuró una ("/imagenes/..."). */
    respaldo: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    cargar: (String?) -> android.graphics.Bitmap? = ::cargarImagenConfiguracion
) {
    var bitmap by remember(source, respaldo) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }

    LaunchedEffect(source, respaldo) {
        if (source.isNullOrBlank() && respaldo.isNullOrBlank()) return@LaunchedEffect
        // Con la API dormida el primer pedido no llega: se repite mientras pueda estar despertando.
        repeat(INTENTOS_IMAGEN) {
            bitmap = withContext(Dispatchers.IO) { (cargar(source) ?: cargar(respaldo))?.asImageBitmap() }
            if (bitmap != null) return@LaunchedEffect
            delay(PAUSA_IMAGEN_MS)
        }
    }

    // La foto aparece con una transición corta sobre el fondo que ya está.
    val aparece by animateFloatAsState(if (bitmap == null) 0f else 1f, tween(if (movimientoReducido()) 0 else 350), label = "foto")
    bitmap?.let {
        Image(bitmap = it, contentDescription = contentDescription, contentScale = contentScale, modifier = modifier.alpha(aparece))
    }
}

@Composable
internal fun MarcaAplicacion(
    appConfig: AppConfigResponse,
    modifier: Modifier = Modifier,
    contentDescription: String = appConfig.nombreVisibleApp(),
    alturaLogo: androidx.compose.ui.unit.Dp = 72.dp,
    mostrarNombre: Boolean = false
) {
    val nombre = appConfig.nombreVisibleApp()
    val nombreGym = appConfig.gymName?.trim()?.takeIf { it.isNotEmpty() } ?: com.saasgym.app.BuildConfig.NOMBRE_APP
    val nombreAppAlineado = appConfig.appName.isNullOrBlank() || appConfig.appName.trim().equals(nombreGym, ignoreCase = true)
    val source = appConfig.logoAppActual() ?: if (nombreAppAlineado) {
        appConfig.logoAccesoActual() ?: appConfig.logoPrincipalActual()
    } else null
    var bitmap by remember(source) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(source) {
        bitmap = withContext(Dispatchers.IO) {
            (cargarImagenConfiguracion(source) ?: cargarImagenConfiguracion(IMAGEN_LOGO_SISTEMA))?.asImageBitmap()
        }
    }

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // El logo del APK sale al instante; el del gimnasio entra encima cuando llega de la API.
        Crossfade(bitmap, animationSpec = tween(if (movimientoReducido()) 0 else 300), label = "logo") { delGimnasio ->
            val tamano = Modifier.fillMaxWidth().height(alturaLogo)
            if (delGimnasio != null) Image(delGimnasio, contentDescription, tamano, contentScale = ContentScale.Fit)
            else Image(painterResource(R.drawable.logo_marca_sistema), contentDescription, tamano, contentScale = ContentScale.Fit)
        }

        if (mostrarNombre) {
            Spacer(Modifier.height(4.dp))
            Text(
                text = nombre,
                color = Color(0xFFD1D1D6),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
