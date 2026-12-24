package com.saasgym.app.ui.screen

import androidx.compose.animation.core.repeatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Easing
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Column
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import android.app.Activity
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.saasgym.app.ui.theme.SiempreOscuro
import com.saasgym.app.ui.theme.LocalSaasGymAccentSoft
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.R
import com.saasgym.app.util.fechaLegible
import com.saasgym.app.util.horaLegible

@Composable
internal fun movimientoReducido(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

/**
 * Un adorno que va de [de] a [a] y vuelve unas pocas veces al entrar en la pantalla, y después se
 * queda en [reposo]: nada en bucle.
 */
@Composable
internal fun vaivenAlEntrar(
    de: Float, a: Float, reposo: Float, duracionMs: Int, curva: Easing = FastOutSlowInEasing, vueltas: Int = 6
): Float {
    val reducir = movimientoReducido()
    val valor = remember { Animatable(if (reducir) reposo else de) }
    LaunchedEffect(Unit) {
        if (reducir) return@LaunchedEffect
        valor.animateTo(a, repeatable(vueltas, tween(duracionMs, easing = curva), RepeatMode.Reverse))
        valor.animateTo(reposo, tween(200))
    }
    return valor.value
}

/** El contenido de una pestaña entra con un fundido corto y un leve ascenso al cambiar. */
@Composable
internal fun AparecePestana(pestana: Int, contenido: @Composable () -> Unit) {
    val reducir = movimientoReducido()
    key(pestana) {
        val entrada = remember { Animatable(if (reducir) 1f else 0f) }
        LaunchedEffect(Unit) { entrada.animateTo(1f, tween(220)) }
        Column(Modifier.graphicsLayer { alpha = entrada.value; translationY = (1f - entrada.value) * 16.dp.toPx() }) { contenido() }
    }
}

/** La imagen se desplaza dentro de la tarjeta recortada mientras el texto queda fijo. */
@Composable
internal fun PortadaMovil(
    imagen: String?,
    modifier: Modifier = Modifier,
    respaldo: String = IMAGEN_FONDO_LOGIN,
    mostrarImagenFallback: Boolean = true,
    desplazamiento: () -> Float = { 0f },
    /**
     * De borde a borde, como el fondo del login: sin esquinas ni márgenes, y el degradado termina
     * en el color del fondo para que la foto se funda con la pantalla, sin línea de separación.
     */
    bordeABorde: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val reducir = movimientoReducido()
    Box(modifier.clip(if (bordeABorde) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(16.dp))) {
        // Arranca en el acento suave de la paleta elegida en la web (antes, un vino fijo). Oscuro también
        // en modo claro: sin foto (p. ej. sin conexión) es lo único que hay detrás del texto blanco.
        // Mide lo mismo que el velo de encima: si no, asoma una línea oscura al pie.
        Box(Modifier.matchParentSize().background(Brush.linearGradient(listOf(
            LocalSaasGymAccentSoft.current.copy(alpha = 0.55f).compositeOver(FONDO_PORTADA),
            FONDO_PORTADA,
            Color(0xFF0C0C0F)
        ))))
        if (!imagen.isNullOrBlank() || mostrarImagenFallback) {
            ImagenMarca(
                source = imagen,
                respaldo = if (mostrarImagenFallback) respaldo else null,
                contentDescription = null,
                modifier = Modifier.matchParentSize().graphicsLayer {
                    scaleX = 1.16f
                    scaleY = 1.16f
                    translationY = if (reducir) 0f else (desplazamiento() * 0.18f).coerceIn(-36.dp.toPx(), 36.dp.toPx())
                }
            )
        }
        Box(Modifier.matchParentSize().background(
            if (bordeABorde) listOf(
                // Oscura bajo el texto y fundida con el fondo solo en el último tramo: en modo
                // claro el fondo es claro y el nombre (blanco) dejaba de leerse.
                0f to Color.Black.copy(alpha = 0.45f),
                0.35f to Color.Black.copy(alpha = 0.15f),
                0.86f to Color.Black.copy(alpha = 0.6f),
                1f to PaletaMovil.Fondo
            ).toTypedArray().let { Brush.verticalGradient(*it) }
            else Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.06f), Color.Black.copy(alpha = 0.28f), Color(0xF20D0D12)))
        ))
        // Sobre la foto con su velo el texto siempre es claro, también con el teléfono en modo claro.
        SiempreOscuro { content() }
    }
}

/** Lo que ocupa la etiqueta de arriba de una portada: con letra grande el título ya no se le encima. */
@Composable
internal fun altoEtiquetaPortada() = 26.dp + with(LocalDensity.current) { 16.sp.toDp() }

private val FONDO_PORTADA = Color(0xFF1B1B20)

/** Las portadas oscuras que hay en pantalla: al pasar de una a otra, por un momento se ven las dos. */
private val portadasOscuras = mutableStateListOf<Any>()

/**
 * La hora y los iconos del teléfono en blanco mientras se vea esta pantalla: detrás hay una foto oscura,
 * también en modo claro. [abajo]: además, la barra de gestos o los tres botones.
 */
@Composable
internal fun IconosClaros(abajo: Boolean = false) {
    val vista = LocalView.current
    val ventana = (LocalContext.current as? Activity)?.window ?: return
    val oscuro = isSystemInDarkTheme()
    DisposableEffect(ventana, oscuro) {
        val yo = Any()
        val barras = WindowCompat.getInsetsController(ventana, vista)
        portadasOscuras += yo
        barras.isAppearanceLightStatusBars = false
        if (abajo) barras.isAppearanceLightNavigationBars = false
        onDispose {
            portadasOscuras -= yo
            if (portadasOscuras.isEmpty()) barras.isAppearanceLightStatusBars = !oscuro
            if (abajo) barras.isAppearanceLightNavigationBars = !oscuro
        }
    }
}

internal fun fechaMovil(valor: String?): String = fechaLegible(valor) ?: "Sin fecha"

/** "2026-11-16T19:37:53.08" -> "7:37 p. m." (hora local del registro). */
internal fun horaMovil(valor: String?): String = horaLegible(valor) ?: "—"
