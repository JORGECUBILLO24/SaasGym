package com.saasgym.app.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Percent
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.RecompensaSocioResponse
import com.saasgym.app.ui.theme.FuenteTitulo
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// ─── Niveles de la llama (como las rachas de TikTok) ────────────────────────

/** Cada nivel tiene su color y su tamaño: a los 15 y a los 30 días la llama crece y cambia. */
internal enum class NivelLlama(
    val nombre: String,
    val tamano: Float,
    val exterior: List<Color>,
    val medio: List<Color>,
    val nucleo: List<Color>,
    val brillo: Color
) {
    APAGADA("Apagada", 0.8f, listOf(Color(0xFF3A3A3F), Color(0xFF2A2A2F)), listOf(Color(0xFF242428), Color(0xFF1C1C20)),
        listOf(Color(0xFF1C1C20), Color(0xFF1C1C20)), Color.Transparent),
    ENCENDIDA("Encendida", 1f, listOf(Color(0xFFFF3B30), Color(0xFFD91E18)), listOf(Color(0xFFFF9500), Color(0xFFFF5E00)),
        listOf(Color(0xFFFFF3B0), Color(0xFFFFCC00)), Color(0xFFFF6A00)),
    EPICA("Épica", 1.18f, listOf(Color(0xFFB026FF), Color(0xFF6A11CB)), listOf(Color(0xFF3D7BFF), Color(0xFF7B3FF2)),
        listOf(Color(0xFFE6F7FF), Color(0xFF7FE3FF)), Color(0xFF9B4DFF)),
    LEGENDARIA("Legendaria", 1.36f, listOf(Color(0xFFFFD54F), Color(0xFFFF8F00)), listOf(Color(0xFFFFF176), Color(0xFFFFB300)),
        listOf(Color(0xFFFFFFFF), Color(0xFFFFF8E1)), Color(0xFFFFC107))
}

/** El nivel que corresponde a la racha (el mismo corte que usa el servidor). */
internal fun nivelDeRacha(racha: Int): NivelLlama = when {
    racha <= 0 -> NivelLlama.APAGADA
    racha < 15 -> NivelLlama.ENCENDIDA
    racha < 30 -> NivelLlama.EPICA
    else -> NivelLlama.LEGENDARIA
}

/** Intensidad dentro del nivel: el brillo crece día a día hasta el siguiente nivel. */
internal fun intensidadLlama(racha: Int): Float = when {
    racha <= 0 -> 0f
    racha < 15 -> 0.45f + 0.55f * (racha / 14f)
    racha < 30 -> 0.6f + 0.4f * ((racha - 15) / 14f)
    else -> 1f
}

/** Días que faltan para el siguiente nivel; null en el máximo. */
internal fun diasParaSiguienteNivel(racha: Int): Int? = when {
    racha < 15 -> 15 - racha
    racha < 30 -> 30 - racha
    else -> null
}

/**
 * Lo que la tarjeta dice debajo de la racha. La racha se gana con una semana de ir y se pierde
 * con la tercera falta del mes, así que un día sin ir no la apaga: solo suma una falta.
 */
internal fun mensajeRacha(racha: Int, fueHoy: Boolean, faltasMes: Int?, faltasPermitidas: Int?, diasParaEncender: Int?): String {
    val restantes = if (faltasPermitidas != null) faltasPermitidas - (faltasMes ?: 0) else null
    return when {
        racha == 0 && diasParaEncender != null && diasParaEncender in 1..6 ->
            if (diasParaEncender == 1) "Te falta 1 día de ir para encender tu llama."
            else "Te faltan $diasParaEncender días de ir para encender tu llama."
        racha == 0 -> "Ve una semana al gym para encender tu llama."
        fueHoy -> "Hoy ya entrenaste. ¡Sigue así!"
        restantes == 1 -> "Si hoy no vienes, pierdes tu racha a fin de día."
        else -> "Si hoy no vienes, cuenta como falta."
    }
}

/**
 * Cuántos días más puede faltar este mes sin perder la racha. La API da el número de la falta que
 * la apaga (3), así que el margen es uno menos: "Puedes faltar 2 días este mes".
 */
internal fun textoFaltas(faltasMes: Int?, faltasPermitidas: Int): String {
    val margen = (faltasPermitidas - 1 - (faltasMes ?: 0)).coerceAtLeast(0)
    return when {
        margen == 0 -> "No puedes faltar más este mes: una falta y pierdes tu racha."
        (faltasMes ?: 0) == 0 -> "Puedes faltar $margen ${if (margen == 1) "día" else "días"} este mes."
        else -> "Puedes faltar $margen ${if (margen == 1) "día" else "días"} más este mes."
    }
}

/** Justo hoy subió de nivel (cumplió 15 o 30 y ya entró): se celebra. */
internal fun subioDeNivelHoy(racha: Int, fueHoy: Boolean): Boolean = fueHoy && (racha == 15 || racha == 30)

// ─── Tarjeta principal ──────────────────────────────────────────────────────

@Composable
internal fun RachaDestacada(
    racha: Int,
    fueHoy: Boolean,
    mejorRacha: Int?,
    faltasMes: Int? = null,
    faltasPermitidas: Int? = null,
    diasParaEncender: Int? = null
) {
    val nivel = nivelDeRacha(racha)
    val acento = if (nivel == NivelLlama.APAGADA) PaletaMovil.TextoSecundario else nivel.brillo
    Surface(shape = RoundedCornerShape(22.dp), color = Color.Transparent, border = BorderStroke(1.dp, acento.copy(alpha = 0.35f))) {
        Column(
            Modifier.fillMaxWidth()
                .background(Brush.linearGradient(listOf(acento.copy(alpha = 0.22f), PaletaMovil.Tarjeta, PaletaMovil.Tarjeta)))
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AnimatedVisibility(visible = subioDeNivelHoy(racha, fueHoy), enter = scaleIn(spring(dampingRatio = 0.45f)) + fadeIn()) {
                Surface(shape = CircleShape, color = acento.copy(alpha = 0.2f)) {
                    Text("¡Subiste a racha ${nivel.nombre}!", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp))
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Llama(racha, Modifier.size(104.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text("Racha", color = PaletaMovil.TextoSecundario, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.Bottom) {
                        NumeroAnimado(racha, TextStyle(fontSize = 50.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold))
                        Spacer(Modifier.width(6.dp))
                        Text(if (racha == 1) "día" else "días", color = PaletaMovil.TextoSuave, fontSize = 16.sp, modifier = Modifier.padding(bottom = 10.dp))
                    }
                    EstadoSuave(if (nivel == NivelLlama.APAGADA) "Apagada" else "Nivel ${nivel.nombre}", acento)
                }
            }
            Text(
                mensajeRacha(racha, fueHoy, faltasMes, faltasPermitidas, diasParaEncender),
                color = if (fueHoy) PaletaMovil.Verde else PaletaMovil.TextoSuave, fontSize = 14.sp, fontWeight = FontWeight.Bold
            )
            if (racha > 0 && faltasPermitidas != null && faltasPermitidas > 0) {
                Text(textoFaltas(faltasMes, faltasPermitidas),
                    color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
            }
            diasParaSiguienteNivel(racha)?.let { faltan ->
                val siguiente = nivelDeRacha(racha + faltan)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    BarraAnimada(1f - faltan / 15f, alto = 6.dp)
                    Text("Faltan $faltan ${if (faltan == 1) "día" else "días"} para la llama ${siguiente.nombre}",
                        color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
                }
            } ?: Text("Llegaste al nivel máximo.", color = acento, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            mejorRacha?.takeIf { it > racha }?.let {
                Text("Tu mejor racha: $it días", color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
            }
        }
    }
}

/**
 * Llama en capas (brillo, exterior, media y núcleo) que parpadea y se mece. Su color y su
 * tamaño dependen del nivel; en Legendaria suelta chispas. Con racha 0 queda apagada.
 */
@Composable
internal fun Llama(racha: Int, modifier: Modifier) {
    val nivel = nivelDeRacha(racha)
    val intensidad by animateFloatAsState(intensidadLlama(racha), spring(dampingRatio = 0.6f, stiffness = 80f), label = "intensidad")
    val tamano by animateFloatAsState(nivel.tamano, spring(dampingRatio = 0.5f, stiffness = 120f), label = "tamano")
    val parpadeo = rememberInfiniteTransition(label = "llama")
    val alto by parpadeo.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(520, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "alto")
    val vaiven by parpadeo.animateFloat(-4f, 4f, infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Reverse), label = "vaiven")
    val nucleo by parpadeo.animateFloat(0.85f, 1.1f, infiniteRepeatable(tween(380, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "nucleo")
    val giro by parpadeo.animateFloat(0f, 360f, infiniteRepeatable(tween(3200, easing = LinearEasing)), label = "chispas")
    val encendida = racha > 0
    Canvas(modifier.semantics { contentDescription = if (encendida) "Racha de $racha días, nivel ${nivel.nombre}" else "Racha apagada" }) {
        val w = size.width
        val h = size.height
        val base = Offset(w / 2, h * 0.95f)
        fun gota(ancho: Float, altura: Float): Path = Path().apply {
            val tope = Offset(base.x, base.y - h * altura)
            moveTo(tope.x, tope.y)
            cubicTo(base.x + w * ancho * 0.25f, base.y - h * altura * 0.65f, base.x + w * ancho, base.y - h * altura * 0.42f, base.x + w * ancho * 0.72f, base.y - h * 0.12f)
            cubicTo(base.x + w * ancho * 0.5f, base.y + h * 0.02f, base.x - w * ancho * 0.5f, base.y + h * 0.02f, base.x - w * ancho * 0.72f, base.y - h * 0.12f)
            cubicTo(base.x - w * ancho, base.y - h * altura * 0.42f, base.x - w * ancho * 0.25f, base.y - h * altura * 0.65f, tope.x, tope.y)
            close()
        }
        val escalaBase = 0.72f * tamano / NivelLlama.LEGENDARIA.tamano + 0.08f
        if (!encendida) {
            scale(escalaBase, escalaBase, pivot = base) {
                drawPath(gota(0.36f, 0.78f), Brush.verticalGradient(nivel.exterior))
                drawPath(gota(0.2f, 0.45f), Brush.verticalGradient(nivel.medio))
            }
            return@Canvas
        }
        val centroBrillo = Offset(w / 2, h * 0.6f)
        drawCircle(Brush.radialGradient(listOf(nivel.brillo.copy(alpha = 0.5f * intensidad), Color.Transparent), center = centroBrillo, radius = w * 0.55f),
            radius = w * 0.55f, center = centroBrillo)
        if (nivel == NivelLlama.LEGENDARIA) {
            // Chispas que giran alrededor de la llama legendaria.
            repeat(6) { i ->
                val angulo = (giro + i * 60f) * PI.toFloat() / 180f
                val radio = w * (0.36f + 0.05f * ((i % 2)))
                drawCircle(Color(0xFFFFF59D).copy(alpha = 0.85f), radius = w * (0.022f + 0.01f * (i % 3)),
                    center = Offset(centroBrillo.x + cos(angulo) * radio, centroBrillo.y + sin(angulo) * radio * 0.8f))
            }
        }
        rotate(vaiven, pivot = base) {
            scale(escalaBase, escalaBase * alto, pivot = base) {
                drawPath(gota(0.38f, 0.92f), Brush.verticalGradient(nivel.exterior, startY = 0f, endY = h))
                drawPath(gota(0.27f, 0.68f), Brush.verticalGradient(nivel.medio, startY = h * 0.3f, endY = h))
                scale(1f, nucleo, pivot = base) {
                    drawPath(gota(0.15f, 0.42f), Brush.verticalGradient(nivel.nucleo, startY = h * 0.5f, endY = h))
                }
            }
        }
    }
}

