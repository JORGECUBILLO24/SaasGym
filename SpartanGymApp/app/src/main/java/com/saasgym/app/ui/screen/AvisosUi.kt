package com.saasgym.app.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.NotificacionResponse
import java.util.Locale

internal enum class CategoriaAviso(val etiqueta: String) {
    COMUNICADO("Comunicado"),
    RUTINA("Rutina"),
    PAGO("Pago"),
    VENCIMIENTO("Vencimiento")
}

internal fun categoriaAviso(tipo: String?): CategoriaAviso {
    val normalizado = tipo?.trim()?.lowercase(Locale.ROOT).orEmpty()
    return when {
        "rutina" in normalizado -> CategoriaAviso.RUTINA
        "pago" in normalizado -> CategoriaAviso.PAGO
        "venc" in normalizado || normalizado == "alerta" -> CategoriaAviso.VENCIMIENTO
        else -> CategoriaAviso.COMUNICADO
    }
}

internal fun contarAvisosNoLeidos(avisos: List<NotificacionResponse>): Int =
    avisos.count { it.leida != true }

internal fun fechaVisibleAviso(fecha: String?): String =
    com.saasgym.app.util.fechaHoraLegible(fecha) ?: "Fecha no disponible"

/** Día del aviso ("2026-12-19T10:20" → "2026-12-19"); null si la API no mandó fecha. */
internal fun diaDelAviso(fecha: String?): String? =
    fecha?.trim()?.takeIf { Regex("""^\d{4}-\d{2}-\d{2}""").containsMatchIn(it) }?.take(10)

/** Avisos agrupados por día, del más reciente al más antiguo; los sin fecha van al final. */
internal fun avisosPorDia(avisos: List<NotificacionResponse>): List<Pair<String?, List<NotificacionResponse>>> =
    avisos.sortedByDescending { it.fechaCreacion.orEmpty() }
        .groupBy { diaDelAviso(it.fechaCreacion) }
        .toList()
        .sortedWith(compareByDescending<Pair<String?, List<NotificacionResponse>>> { it.first != null }.thenByDescending { it.first.orEmpty() })

private fun colorDe(c: CategoriaAviso): Color = when (c) {
    CategoriaAviso.COMUNICADO -> Color(0xFF60A5FA)
    CategoriaAviso.RUTINA -> Color(0xFFC084FC)
    CategoriaAviso.PAGO -> Color(0xFF4ADE80)
    CategoriaAviso.VENCIMIENTO -> Color(0xFFFBBF24)
}

private fun iconoDe(c: CategoriaAviso): ImageVector = when (c) {
    CategoriaAviso.COMUNICADO -> Icons.Rounded.Campaign
    CategoriaAviso.RUTINA -> Icons.Rounded.FitnessCenter
    CategoriaAviso.PAGO -> Icons.Rounded.Payments
    CategoriaAviso.VENCIMIENTO -> Icons.Rounded.EventBusy
}

@Composable
internal fun TabAvisos(
    onVolver: () -> Unit,
    /** Null: la API todavía no los devolvió. */
    avisos: List<NotificacionResponse>?,
    error: String?,
    mensajeAccion: String?,
    onReintentar: () -> Unit,
    onAbrir: (NotificacionResponse) -> Unit,
    sinDato: String = "—"
) {
    var soloNuevos by rememberSaveable { mutableStateOf(false) }
    val nuevos = contarAvisosNoLeidos(avisos.orEmpty())
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        BotonVolver(onVolver)
        Column { SeccionHeader("Avisos", "Comunicados, rutinas y novedades de tu gimnasio") }
        mensajeAccion?.let { Mensaje(it, esError = true) }

        when {
            error != null -> Surface(
                modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
                color = PaletaMovil.ErrorFondo, border = BorderStroke(1.dp, PaletaMovil.ErrorBorde)
            ) {
                Column(Modifier.padding(14.dp)) {
                    Text("No se pudieron cargar los avisos.", color = PaletaMovil.Texto, fontWeight = FontWeight.SemiBold)
                    Text(error, color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
                    TextButton(onClick = onReintentar) { Text("Reintentar", color = MaterialTheme.colorScheme.primary) }
                }
            }
            avisos == null -> AvisosVacio(sinDato)
            avisos.isEmpty() -> AvisosVacio("No tienes avisos")
            else -> {
                if (nuevos > 0) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pildora("Todos (${avisos.size})", !soloNuevos) { soloNuevos = false }
                        Pildora("Nuevos ($nuevos)", soloNuevos) { soloNuevos = true }
                    }
                }
                val visibles = if (soloNuevos && nuevos > 0) avisos.filter { it.leida != true } else avisos
                AnimatedContent(
                    targetState = soloNuevos && nuevos > 0,
                    transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) },
                    label = "filtroAvisos"
                ) { _ ->
                    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                        var indice = 0
                        avisosPorDia(visibles).forEach { (dia, delDia) ->
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Entrada(indice++) { EncabezadoDia(dia, delDia.size) }
                                delDia.forEach { aviso -> Entrada(indice++) { TarjetaAviso(aviso) { onAbrir(aviso) } } }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AvisosVacio(texto: String) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = PaletaMovil.Tarjeta, border = BorderStroke(1.dp, PaletaMovil.Borde)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Rounded.NotificationsNone, null, tint = PaletaMovil.TextoSecundario, modifier = Modifier.size(32.dp))
            Spacer(Modifier.size(8.dp))
            Text(texto, color = PaletaMovil.TextoSecundario, fontSize = 15.sp)
        }
    }
}

/** Cuadro de fecha (número del día y mes) con el día escrito al lado: separa los avisos por día. */
@Composable
private fun EncabezadoDia(dia: String?, cantidad: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dia != null) {
            CuadroFecha(dia)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(tituloFecha(dia), color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (cantidad == 1) "1 aviso" else "$cantidad avisos", color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
            }
        } else {
            Text("Sin fecha", color = PaletaMovil.TextoSecundario, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Aviso compacto: ícono de su categoría, título, mensaje en 2 líneas y hora. Al tocarlo se
 * abre completo y se marca como leído; "nuevo" es un punto rojo, no un borde que grite.
 */
@Composable
private fun TarjetaAviso(aviso: NotificacionResponse, onAbrir: () -> Unit) {
    val categoria = categoriaAviso(aviso.tipo)
    val leida = aviso.leida == true
    val color = colorDe(categoria)
    var abierto by rememberSaveable(aviso.id) { mutableStateOf(false) }
    val fondo by animateColorAsState(if (leida) PaletaMovil.TarjetaOscura else PaletaMovil.Tarjeta, tween(400), label = "fondoAviso")
    Surface(
        onClick = { abierto = !abierto; onAbrir() },
        modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {
            contentDescription = (if (leida) "" else "Nuevo. ") + "${categoria.etiqueta}: ${aviso.titulo.orEmpty()}"
        },
        shape = RoundedCornerShape(16.dp),
        color = fondo,
        border = BorderStroke(1.dp, PaletaMovil.Borde)
    ) {
        Row(Modifier.padding(14.dp).animateContentSize(), verticalAlignment = Alignment.Top) {
            Box(Modifier.size(42.dp).clip(CircleShape).background(color.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
                Icon(iconoDe(categoria), null, tint = color, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(categoria.etiqueta, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(com.saasgym.app.util.horaLegible(aviso.fechaCreacion).orEmpty(), color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
                    AnimatedVisibility(visible = !leida, enter = scaleIn() + fadeIn(), exit = scaleOut() + fadeOut()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                            Spacer(Modifier.width(4.dp))
                            Text("Nuevo", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Text(aviso.titulo?.ifBlank { null } ?: "Aviso", color = PaletaMovil.Texto, fontSize = 16.sp,
                    fontWeight = if (leida) FontWeight.SemiBold else FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                aviso.mensaje?.takeIf { it.isNotBlank() && it != aviso.titulo }?.let {
                    Text(it, color = PaletaMovil.TextoSuave, fontSize = 14.sp, lineHeight = 20.sp,
                        maxLines = if (abierto) Int.MAX_VALUE else 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}
