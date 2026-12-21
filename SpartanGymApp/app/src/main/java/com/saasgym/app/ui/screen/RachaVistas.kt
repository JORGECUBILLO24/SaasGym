package com.saasgym.app.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.EmojiEvents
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.RecompensaRachaResponse
import com.saasgym.app.network.RecompensaSocioResponse
import com.saasgym.app.ui.theme.FuenteTitulo

// ─── Recompensas: una ruta con paradas ──────────────────────────────────────

private fun iconoRecompensa(r: RecompensaRachaResponse?): ImageVector = when (r?.tipo) {
    "DESCUENTO" -> Icons.Rounded.Percent
    "PREMIO" -> Icons.Rounded.CardGiftcard
    else -> Icons.Rounded.EmojiEvents
}

/** Avance de la ruta: la racha frente a la última parada (0 a 1). */
internal fun avanceRuta(racha: Int, paradas: List<Int>): Float {
    val maximo = paradas.maxOrNull() ?: return 0f
    return if (maximo <= 0) 0f else (racha.toFloat() / maximo).coerceIn(0f, 1f)
}

/**
 * Solo aparece si el gimnasio definió recompensas. Una ruta que se llena hasta tu racha, con
 * una parada por recompensa (las ganadas se marcan con un rebote; la próxima late), y abajo
 * la próxima recompensa destacada. Sin reglas no se muestra nada: queda solo la llama.
 */
@Composable
internal fun RecompensasRacha(racha: Int, recompensas: List<RecompensaSocioResponse>, siguiente: RecompensaSocioResponse?) {
    val acento = MaterialTheme.colorScheme.primary
    val ordenadas = recompensas.filter { it.recompensa != null }.sortedBy { it.recompensa?.dias ?: 0 }
    val ganadas = ordenadas.count { it.alcanzada == true }
    val paradas = ordenadas.map { it.recompensa?.dias ?: 0 }
    var iniciado by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { iniciado = true }
    val avance by animateFloatAsState(if (iniciado) avanceRuta(racha, paradas) else 0f, tween(1100, easing = FastOutSlowInEasing), label = "ruta")
    val latido = rememberInfiniteTransition(label = "latido")
    val pulso by latido.animateFloat(1f, 1.25f, infiniteRepeatable(tween(800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulso")

    var verGanadas by rememberSaveable { mutableStateOf(false) }
    val giro by animateFloatAsState(if (verGanadas) 180f else 0f, tween(250), label = "giro")

    Tarjeta {
        // Encabezado como el de los paneles: icono, título y una sola línea de resumen.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(acento.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(iconoRecompensa(siguiente?.recompensa), null, tint = acento, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text("Recompensas", color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(resumenRecompensas(siguiente), color = if (siguiente == null) PaletaMovil.Verde else PaletaMovil.TextoSuave,
                    fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            siguiente?.diasFaltantes?.let { faltan ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    NumeroAnimado(faltan, TextStyle(fontSize = 22.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold))
                    Text(if (faltan == 1) "día" else "días", color = PaletaMovil.TextoSecundario, fontSize = 11.sp)
                }
            }
        }

        // La ruta: línea que se llena y una parada por recompensa.
        BoxWithConstraints(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp)) {
            val ancho = maxWidth
            val maximo = (paradas.maxOrNull() ?: 1).coerceAtLeast(1)
            Box(Modifier.fillMaxWidth().height(6.dp).align(Alignment.CenterStart).offset(y = (-8).dp).clip(RoundedCornerShape(3.dp)).background(PaletaMovil.TarjetaOscura))
            Box(
                Modifier.fillMaxWidth(avance).height(6.dp).align(Alignment.CenterStart).offset(y = (-8).dp).clip(RoundedCornerShape(3.dp))
                    .background(Brush.horizontalGradient(listOf(Color(0xFFFF9500), acento)))
            )
            ordenadas.forEachIndexed { i, item ->
                val r = item.recompensa ?: return@forEachIndexed
                val ganada = item.alcanzada == true
                val esSiguiente = item.recompensa?.id == siguiente?.recompensa?.id
                val nodo = 30.dp
                val x = ancho * ((r.dias ?: 0).toFloat() / maximo) - nodo / 2
                val aparece by animateFloatAsState(if (iniciado) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = 260f), label = "nodo$i")
                Column(
                    Modifier.offset(x = x).width(nodo).semantics(mergeDescendants = true) {
                        contentDescription = "${r.dias} días: ${r.titulo}" + if (ganada) ", ganada" else ""
                    },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        Modifier.size(nodo).graphicsLayer {
                            val e = aparece * if (esSiguiente) pulso.coerceAtMost(1.12f) else 1f
                            scaleX = e; scaleY = e
                        }.clip(CircleShape)
                            .background(
                                when {
                                    ganada -> Brush.linearGradient(listOf(Color(0xFF34D399), PaletaMovil.Verde))
                                    esSiguiente -> Brush.linearGradient(listOf(acento.copy(alpha = 0.35f), acento.copy(alpha = 0.2f)))
                                    else -> Brush.linearGradient(listOf(PaletaMovil.TarjetaOscura, PaletaMovil.TarjetaOscura))
                                }
                            )
                            .border(2.dp, if (ganada) Color.Transparent else if (esSiguiente) acento else PaletaMovil.Borde, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(if (ganada) Icons.Rounded.Check else iconoRecompensa(r), null,
                            tint = if (ganada) Color.White else if (esSiguiente) acento else PaletaMovil.TextoSecundario, modifier = Modifier.size(16.dp))
                    }
                    Text("${r.dias}d", color = if (ganada) PaletaMovil.Verde else PaletaMovil.TextoSecundario, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Las ganadas quedan plegadas: una línea que se abre si las quieres ver.
        if (ganadas > 0) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(PaletaMovil.Borde))
            Column(Modifier.fillMaxWidth().animateContentSize()) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { verGanadas = !verGanadas }
                        .semantics { stateDescription = if (verGanadas) "Abierto" else "Cerrado" }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Check, null, tint = PaletaMovil.Verde, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Ganadas", color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.width(6.dp))
                    Text("$ganadas de ${ordenadas.size}", color = PaletaMovil.TextoSecundario, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.ExpandMore, if (verGanadas) "Cerrar" else "Abrir", tint = PaletaMovil.TextoSecundario, modifier = Modifier.rotate(giro))
                }
                AnimatedVisibility(visible = verGanadas, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ordenadas.filter { it.alcanzada == true }.forEach { item ->
                            val r = item.recompensa ?: return@forEach
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(iconoRecompensa(r), null, tint = PaletaMovil.Verde, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(10.dp))
                                Text(r.titulo.orEmpty(), color = PaletaMovil.TextoSuave, fontSize = 14.sp, modifier = Modifier.weight(1f),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${r.dias} días", color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
                            }
                        }
                        Text("Muéstralas en recepción para reclamarlas.", color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

/** Una línea: la próxima recompensa, o que ya se ganaron todas. */
internal fun resumenRecompensas(siguiente: RecompensaSocioResponse?): String {
    val titulo = siguiente?.recompensa?.titulo?.takeIf { it.isNotBlank() } ?: return "¡Ganaste todas las recompensas!"
    return "Próxima: $titulo"
}

// ─── Calendario: los días seguidos se unen en una banda ─────────────────────

/** Semanas (lunes a domingo) del mes de [hoy]; null en los días que no son de ese mes. */
internal fun semanasDelMes(hoy: String): List<List<String?>> {
    val mes = hoy.take(7)
    var lunes = lunesDe("$mes-01")
    val semanas = mutableListOf<List<String?>>()
    while (lunes.take(7) <= mes) {
        semanas += (0..6).map { sumarDias(lunes, it).takeIf { d -> d.take(7) == mes } }
        lunes = sumarDias(lunes, 7)
    }
    return semanas
}

/** Cómo se une un día con sus vecinos de la misma semana en la banda de racha. */
internal enum class TramoBanda { NINGUNO, SOLO, INICIO, MEDIO, FIN }

internal fun tramoBanda(semana: List<String?>, indice: Int, asistencia: Set<String>): TramoBanda {
    val dia = semana[indice] ?: return TramoBanda.NINGUNO
    if (dia !in asistencia) return TramoBanda.NINGUNO
    val antes = semana.getOrNull(indice - 1)?.let { it in asistencia } == true
    val despues = semana.getOrNull(indice + 1)?.let { it in asistencia } == true
    return when {
        antes && despues -> TramoBanda.MEDIO
        antes -> TramoBanda.FIN
        despues -> TramoBanda.INICIO
        else -> TramoBanda.SOLO
    }
}

/** El texto de la semana: "6 visitas · meta cumplida" en vez de "6 de 3". */
internal fun textoSemana(visitas: Int, meta: Int): String = when {
    visitas >= meta -> "$visitas ${if (visitas == 1) "visita" else "visitas"} · meta cumplida"
    else -> "$visitas de $meta esta semana"
}

private val MESES_LARGOS = arrayOf("Enero", "Febrero", "Marzo", "Abril", "Mayo", "Junio", "Julio", "Agosto", "Septiembre", "Octubre", "Noviembre", "Diciembre")

/**
 * El mes como calendario de racha: los días seguidos se unen en una banda del color de tu
 * llama, cada visita aparece con un rebote escalonado y hoy late con un anillo. Los días
 * sin visita quedan en gris suave para no hacer ruido.
 */
@Composable
internal fun CalendarioAsistencia(asistencia: Set<String>, hoy: String, metaSemanal: Int, visitasSemana: Int, racha: Int = 0) {
    val nivel = nivelDeRacha(racha.coerceAtLeast(1))
    val colorBanda = nivel.brillo
    val semanas = semanasDelMes(hoy)
    val visitasMes = asistencia.count { it.take(7) == hoy.take(7) }
    var iniciado by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { iniciado = true }
    val latido = rememberInfiniteTransition(label = "hoy")
    val anillo by latido.animateFloat(0.35f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "anillo")
    val cumplida = visitasSemana >= metaSemanal

    Tarjeta {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Tu mes en el gym", color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(MESES_LARGOS[hoy.substring(5, 7).toInt() - 1], color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
            }
            Row(verticalAlignment = Alignment.Bottom) {
                NumeroAnimado(visitasMes, TextStyle(fontSize = 30.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold))
                Text(if (visitasMes == 1) " visita" else " visitas", color = PaletaMovil.TextoSecundario, fontSize = 13.sp, modifier = Modifier.padding(bottom = 5.dp))
            }
        }
        EstadoSuave(textoSemana(visitasSemana, metaSemanal), if (cumplida) PaletaMovil.Verde else PaletaMovil.TextoSuave)

        Row(Modifier.fillMaxWidth()) {
            listOf("L", "M", "M", "J", "V", "S", "D").forEach {
                Text(it, color = PaletaMovil.TextoSecundario, fontSize = 12.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        var orden = 0
        semanas.forEachIndexed { s, semana ->
            Row(Modifier.fillMaxWidth().height(46.dp)) {
                semana.forEachIndexed { d, dia ->
                    val tramo = tramoBanda(semana, d, asistencia)
                    val retraso = if (tramo != TramoBanda.NINGUNO) orden++ else 0
                    val aparece by animateFloatAsState(if (iniciado) 1f else 0f,
                        tween(380, delayMillis = 35 * retraso, easing = FastOutSlowInEasing), label = "dia$s$d")
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        // Banda que une los días seguidos: sus extremos redondeados, el medio recto.
                        if (tramo != TramoBanda.NINGUNO && tramo != TramoBanda.SOLO) {
                            val forma = when (tramo) {
                                TramoBanda.INICIO -> RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
                                TramoBanda.FIN -> RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
                                else -> RoundedCornerShape(0)
                            }
                            Box(Modifier.fillMaxWidth().height(34.dp).graphicsLayer { alpha = aparece }
                                .padding(start = if (tramo == TramoBanda.INICIO) 4.dp else 0.dp, end = if (tramo == TramoBanda.FIN) 4.dp else 0.dp)
                                .clip(forma).background(colorBanda.copy(alpha = 0.22f)))
                        }
                        if (dia != null) {
                            val fue = tramo != TramoBanda.NINGUNO
                            val esHoy = dia == hoy
                            Box(
                                Modifier.size(34.dp)
                                    .graphicsLayer { if (fue) { scaleX = aparece; scaleY = aparece } }
                                    .clip(CircleShape)
                                    .background(if (fue) Brush.linearGradient(nivel.exterior) else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                                    .then(if (esHoy) Modifier.border(2.dp, Color.White.copy(alpha = anillo), CircleShape) else Modifier)
                                    .semantics { contentDescription = "${tituloFecha(dia, hoy)}: ${if (fue) "fuiste al gym" else "sin visita"}" },
                                contentAlignment = Alignment.Center
                            ) {
                                if (fue) Icon(Icons.Rounded.LocalFireDepartment, null, tint = Color.White, modifier = Modifier.size(17.dp))
                                else Text(numeroDia(dia), color = if (dia > hoy) PaletaMovil.TextoFuturo else PaletaMovil.TextoSecundario,
                                    fontSize = 13.sp, fontWeight = if (esHoy) FontWeight.Bold else FontWeight.Normal)
                            }
                        }
                    }
                }
            }
        }
    }
}
