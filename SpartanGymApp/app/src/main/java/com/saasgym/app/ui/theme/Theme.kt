package com.saasgym.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/** El azul del logo de SaasGym: se usa mientras el gimnasio no tenga su propio color. */
val AzulSaasGym = Color(0xFF1F5CB8)
val LocalSaasGymAccent = staticCompositionLocalOf { AzulSaasGym }

/**
 * Acento suave de la paleta que se elige en la web (Configuración → Apariencia). Si la web no
 * lo manda se calcula igual que allá: el acento mezclado con 62 % de negro.
 */
val LocalSaasGymAccentSoft = staticCompositionLocalOf { acentoSuaveDe(AzulSaasGym) }

fun acentoSuaveDe(acento: Color): Color = lerp(acento, Color.Black, 0.62f)

/**
 * El acento de la web ajustado para leerse sobre el fondo: si no llega a 4.5:1 de contraste se
 * aclara (modo oscuro) u oscurece (modo claro) lo justo, con el mismo tono. Así cualquier color
 * elegido en la web sirve para textos, íconos y bordes en los dos modos.
 */
fun acentoLegible(acento: Color, fondo: Color, minimo: Float = 4.5f): Color {
    val destino = if (fondo.luminance() < 0.5f) Color.White else Color.Black
    var paso = 0f
    var color = acento
    while (contraste(color, fondo) < minimo && paso < 1f) {
        paso += 0.05f
        color = lerp(acento, destino, paso)
    }
    return color
}

/** Texto sobre un relleno del acento: blanco o casi negro, el que más contraste. */
fun textoSobre(relleno: Color): Color =
    if (contraste(Color.White, relleno) >= contraste(Color(0xFF111114), relleno)) Color.White else Color(0xFF111114)

fun contraste(a: Color, b: Color): Float {
    val la = a.luminance() + 0.05f
    val lb = b.luminance() + 0.05f
    return if (la > lb) la / lb else lb / la
}

/** true si el teléfono está en modo oscuro: la app sigue el modo del sistema. */
val LocalModoOscuro = staticCompositionLocalOf { true }

private fun darkSaasGymColorScheme(accentColor: Color) = darkColorScheme(
    primary = accentColor,
    secondary = accentColor,
    tertiary = accentColor,
    onPrimary = textoSobre(accentColor),
    onSecondary = textoSobre(accentColor),
    onTertiary = textoSobre(accentColor),
    background = Fondo,
    surface = Superficie,
    surfaceContainer = SuperficieElevada,
    surfaceVariant = SuperficieVariante,
    onSurfaceVariant = TextoSecundario,
    outline = Color(0xFF767676),
    outlineVariant = Borde,
    onBackground = Color.White,
    onSurface = Color.White
)

private fun lightSaasGymColorScheme(accentColor: Color) = lightColorScheme(
    primary = accentColor,
    secondary = accentColor,
    tertiary = accentColor,
    background = FondoClaro,
    surface = Color.White,
    surfaceContainer = SuperficieClara,
    surfaceVariant = SuperficieVarianteClara,
    onSurfaceVariant = TextoSecundarioClaro,
    outline = Color(0xFF8A8F99),
    outlineVariant = BordeClaro,
    onPrimary = textoSobre(accentColor),
    onSecondary = textoSobre(accentColor),
    onTertiary = textoSobre(accentColor),
    onBackground = TextoClaro,
    onSurface = TextoClaro
)

/**
 * Zona que siempre se ve oscura (login y portadas sobre la foto del gimnasio con su velo):
 * tema oscuro completo, con el mismo acento de la web.
 */
@Composable
fun SiempreOscuro(content: @Composable () -> Unit) {
    SaasGymAppTheme(
        darkTheme = true,
        accentColor = LocalSaasGymAccent.current,
        accentSoftColor = LocalSaasGymAccentSoft.current,
        content = content
    )
}

/** Tres radios para toda la app: controles pequeños, campos/botones y tarjetas. */
val Formas = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun SaasGymAppTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    accentColor: Color = AzulSaasGym,
    accentSoftColor: Color? = null,
    content: @Composable () -> Unit
) {
    // El acento se ajusta al modo para que siempre se lea (ver acentoLegible).
    val acento = acentoLegible(accentColor, if (darkTheme) Color(0xFF1B1B20) else Color.White)
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> darkSaasGymColorScheme(acento)
        else -> lightSaasGymColorScheme(acento)
    }

    CompositionLocalProvider(
        LocalModoOscuro provides darkTheme,
        LocalSaasGymAccent provides acento,
        LocalSaasGymAccentSoft provides (accentSoftColor ?: acentoSuaveDe(accentColor))
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = Formas
        ) {
            // Todo lo que se toca rebota un poco (dentro de MaterialTheme, que pone su propia onda).
            CompositionLocalProvider(
                androidx.compose.foundation.LocalIndication provides com.saasgym.app.ui.components.IndicacionRebote,
                // Sin esto, lo que no pone su color (una flecha, un título) sale negro también en oscuro.
                androidx.compose.material3.LocalContentColor provides colorScheme.onBackground,
                content = content
            )
        }
    }
}
