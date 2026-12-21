package com.saasgym.app.ui.screen

import android.provider.Settings
import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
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
    Box(modifier.clip(if (bordeABorde) androidx.compose.ui.graphics.RectangleShape else RoundedCornerShape(16.dp))
        // Arranca en el acento suave de la paleta elegida en la web (antes, un vino fijo).
        .background(Brush.linearGradient(listOf(
            LocalSaasGymAccentSoft.current.copy(alpha = 0.55f).compositeOver(PaletaMovil.Tarjeta),
            PaletaMovil.Tarjeta,
            Color(0xFF0C0C0F)
        )))) {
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
                0.8f to Color.Black.copy(alpha = 0.55f),
                1f to PaletaMovil.Fondo
            ).toTypedArray().let { Brush.verticalGradient(*it) }
            else Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.06f), Color.Black.copy(alpha = 0.28f), Color(0xF20D0D12)))
        ))
        // Sobre la foto con su velo el texto siempre es claro, también con el teléfono en modo claro.
        SiempreOscuro { content() }
    }
}

internal fun fechaMovil(valor: String?): String = fechaLegible(valor) ?: "Sin fecha"

/** "2026-11-16T19:37:53.08" -> "7:37 p. m." (hora local del registro). */
internal fun horaMovil(valor: String?): String = horaLegible(valor) ?: "—"
