package com.saasgym.app.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.DiaHorarioResponse
import com.saasgym.app.network.HorarioGeneralResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.ui.components.escalaAlPresionar
import java.util.Calendar
import java.util.Locale

// Horario del gimnasio para el socio: el horario general, cómo queda hoy, el calendario del mes
// con los días cerrados y especiales, y las notas que dejó el gimnasio. Lo arma el admin en la web.

internal val SEMANA = listOf("L" to "Lunes", "M" to "Martes", "M" to "Miércoles",
    "J" to "Jueves", "V" to "Viernes", "S" to "Sábado", "D" to "Domingo")
private val MESES_HORARIO = arrayOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto",
    "septiembre", "octubre", "noviembre", "diciembre")
private val MESES_CORTOS_HORARIO = arrayOf("Ene", "Feb", "Mar", "Abr", "May", "Jun", "Jul", "Ago", "Sep", "Oct", "Nov", "Dic")
private val CODIGOS = listOf("LU", "MA", "MI", "JU", "VI", "SA", "DO")
private val CORTOS = mapOf("LU" to "Lu", "MA" to "Ma", "MI" to "Mi", "JU" to "Ju", "VI" to "Vi", "SA" to "Sa", "DO" to "Do")

// ─── Funciones puras (probadas en HorarioGymTest) ─────────────────────────────

/** «21:05» → «09:05 PM». */
internal fun hora12(hhmm: String?): String {
    val p = hhmm?.split(":") ?: return ""
    val h = p.getOrNull(0)?.toIntOrNull() ?: return ""
    val m = p.getOrNull(1)?.take(2) ?: return ""
    val h12 = if (h % 12 == 0) 12 else h % 12
    return String.format(Locale.ROOT, "%02d:%s %s", h12, m, if (h < 12) "AM" else "PM")
}

/** «Todos los días», «Lunes a viernes», «Lunes a sábado», «Lu a Ju» o «Lu, Mi, Vi». */
internal fun textoDiasSemana(dias: List<String>?): String {
    val elegidos = CODIGOS.filter { dias.orEmpty().contains(it) }
    if (elegidos.isEmpty()) return "Sin días"
    if (elegidos.size == 7) return "Todos los días"
    if (elegidos == CODIGOS.take(5)) return "Lunes a viernes"
    if (elegidos == CODIGOS.take(6)) return "Lunes a sábado"
    val indices = elegidos.map { CODIGOS.indexOf(it) }
    val seguidos = indices.zipWithNext().all { (a, b) -> b == a + 1 }
    return if (seguidos && elegidos.size > 2) "${CORTOS[elegidos.first()]} a ${CORTOS[elegidos.last()]}"
    else elegidos.joinToString(", ") { CORTOS.getValue(it) }
}

/** Las 42 celdas (6 semanas de lunes a domingo) del calendario de un mes; null fuera del mes. */
internal fun celdasMes(anio: Int, mes0: Int): List<String?> {
    val c = Calendar.getInstance().apply { clear(); set(anio, mes0, 1) }
    val vacias = (c.get(Calendar.DAY_OF_WEEK) - Calendar.MONDAY + 7) % 7
    val dias = c.getActualMaximum(Calendar.DAY_OF_MONTH)
    return List(42) { i ->
        val dia = i - vacias + 1
        if (dia in 1..dias) String.format(Locale.ROOT, "%04d-%02d-%02d", anio, mes0 + 1, dia) else null
    }
}

/** Lo que dice la tarjeta de hoy. */
internal fun mensajeDia(dia: DiaHorarioResponse?, esHoy: Boolean): String {
    val cuando = if (esHoy) "Hoy" else "Ese día"
    return when (dia?.estado) {
        "ABIERTO" -> "$cuando abre de ${hora12(dia.apertura)} a ${hora12(dia.cierre)}"
        "CERRADO" -> "$cuando el gimnasio está cerrado"
        else -> "El gimnasio aún no publicó el horario de ${if (esHoy) "hoy" else "ese día"}"
    }
}

/** «diciembre de 2026». */
internal fun tituloMes(anio: Int, mes0: Int): String = "${MESES_HORARIO[mes0]} de $anio"

// ─── Pantalla ────────────────────────────────────────────────────────────────

@Composable
fun HorarioGymUsuario(onVolver: () -> Unit) {
    val hoy = remember { hoyIso() }
    val inicio = remember { calendarioDe(hoy) }
    var anio by remember { mutableIntStateOf(inicio.get(Calendar.YEAR)) }
    var mes by remember { mutableIntStateOf(inicio.get(Calendar.MONTH)) }
    var general by remember { mutableStateOf<HorarioGeneralResponse?>(null) }
    var dias by remember { mutableStateOf<Map<String, DiaHorarioResponse>>(emptyMap()) }
    var diaHoy by remember { mutableStateOf<DiaHorarioResponse?>(null) }
    var seleccionado by remember { mutableStateOf<String?>(null) }
    var eligiendoMes by remember { mutableStateOf(false) }
    var cargando by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    val celdas = remember(anio, mes) { celdasMes(anio, mes) }

    LaunchedEffect(anio, mes) {
        cargando = true
        error = null
        try {
            val desde = celdas.first { it != null }!!
            val hasta = celdas.last { it != null }!!
            val r = RetrofitClient.apiService.horario(desde, hasta)
            val cuerpo = r.body()
            if (!r.isSuccessful || cuerpo == null) throw java.io.IOException("(${r.code()})")
            general = cuerpo.general
            dias = cuerpo.dias.orEmpty().filter { it.fecha != null }.associateBy { it.fecha!! }
            dias[hoy]?.let { diaHoy = it }
            if (diaHoy == null && hoy.take(7) != desde.take(7)) {
                RetrofitClient.apiService.horario(hoy, hoy).body()?.dias?.firstOrNull()?.let { diaHoy = it }
            }
        } catch (e: Exception) {
            error = "No se pudo cargar el horario. ${motivoFallo(null)}"
        } finally {
            cargando = false
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BotonVolver(onVolver)
        SeccionHeader("Horario", "Cuándo abre el gimnasio")

        // Hoy
        Surface(shape = RoundedCornerShape(18.dp), color = PaletaMovil.Tarjeta) {
            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                val abierto = diaHoy?.estado == "ABIERTO"
                Box(Modifier.size(44.dp).clip(CircleShape)
                    .background((if (abierto) PaletaMovil.Verde else PaletaMovil.Error).copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Schedule, null, tint = if (abierto) PaletaMovil.Verde else PaletaMovil.Error)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(if (cargando && diaHoy == null) "Cargando…" else mensajeDia(diaHoy, esHoy = true),
                        color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    diaHoy?.nota?.let { Text(it, color = PaletaMovil.Ambar, fontSize = 13.sp) }
                }
            }
        }

        // Horario general
        general?.let { g ->
            Surface(shape = RoundedCornerShape(16.dp), color = PaletaMovil.TarjetaOscura) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text("HORARIO GENERAL", color = PaletaMovil.TextoSecundario, fontSize = 11.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Bold)
                    Text("${textoDiasSemana(g.diasSemana)} · ${hora12(g.apertura)} a ${hora12(g.cierre)}",
                        color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }

        // Calendario
        Surface(shape = RoundedCornerShape(18.dp), color = PaletaMovil.Tarjeta) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = {
                        if (eligiendoMes) anio-- else if (mes == 0) { mes = 11; anio-- } else mes--
                        seleccionado = null
                    }) { Icon(Icons.Rounded.ChevronLeft, if (eligiendoMes) "Año anterior" else "Mes anterior", tint = PaletaMovil.Texto) }
                    // Al tocar el mes salen los meses del año para ir a cualquiera (solo consulta).
                    Row(
                        Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClickLabel = "Elegir otro mes") { eligiendoMes = !eligiendoMes }
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(if (eligiendoMes) "$anio" else tituloMes(anio, mes).replaceFirstChar { it.uppercase() },
                            color = PaletaMovil.Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Icon(if (eligiendoMes) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, null,
                            tint = PaletaMovil.TextoSecundario, modifier = Modifier.padding(start = 4.dp).size(20.dp))
                    }
                    IconButton(onClick = {
                        if (eligiendoMes) anio++ else if (mes == 11) { mes = 0; anio++ } else mes++
                        seleccionado = null
                    }) { Icon(Icons.Rounded.ChevronRight, if (eligiendoMes) "Año siguiente" else "Mes siguiente", tint = PaletaMovil.Texto) }
                }
                if (eligiendoMes) {
                    SelectorMeses(anio, mesElegido = mes, esteAnio = anio == inicio.get(Calendar.YEAR)) { m ->
                        mes = m
                        eligiendoMes = false
                        seleccionado = null
                    }
                    return@Column
                }
                Row(Modifier.fillMaxWidth()) {
                    SEMANA.forEach { (corto, _) ->
                        Text(corto, color = PaletaMovil.TextoSecundario, fontSize = 11.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
                celdas.chunked(7).forEach { semana ->
                    if (semana.all { it == null }) return@forEach
                    Row(Modifier.fillMaxWidth()) {
                        semana.forEach { iso ->
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp)) {
                                if (iso != null) CeldaDia(iso, dias[iso], iso == hoy, iso == seleccionado) {
                                    seleccionado = if (seleccionado == iso) null else iso
                                }
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Leyenda(PaletaMovil.Error.copy(alpha = 0.45f), "Cerrado")
                    Leyenda(PaletaMovil.Ambar, "Especial")
                }
            }
        }

        // Detalle del día tocado
        seleccionado?.let { iso ->
            val dia = dias[iso]
            Surface(shape = RoundedCornerShape(16.dp), color = PaletaMovil.TarjetaOscura, border = BorderStroke(1.dp, PaletaMovil.Borde)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(tituloFecha(iso, hoy), color = PaletaMovil.Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    Text(mensajeDia(dia, esHoy = iso == hoy), color = PaletaMovil.TextoSuave, fontSize = 14.sp)
                    dia?.nota?.let { Text(it, color = PaletaMovil.Ambar, fontSize = 13.sp) }
                }
            }
        }

        // Días especiales del mes
        val especiales = celdas.filterNotNull().mapNotNull { dias[it] }.filter { it.especial == true }
        if (especiales.isNotEmpty()) {
            Text("Días especiales de ${tituloMes(anio, mes)}", color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            especiales.forEach { d ->
                FilaTarjeta(
                    titulo = tituloFecha(d.fecha!!, hoy),
                    detalle = listOfNotNull(mensajeDia(d, esHoy = d.fecha == hoy).removePrefix("Ese día ").replaceFirstChar { it.uppercase() }, d.nota).joinToString(" · "),
                    onClick = { seleccionado = d.fecha },
                    inicio = { Icon(Icons.Rounded.Event, null, tint = PaletaMovil.Ambar, modifier = Modifier.align(Alignment.Center).size(20.dp)) }
                )
            }
        }

        error?.let { Text(it, color = PaletaMovil.Error, fontSize = 13.sp) }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun CeldaDia(iso: String, dia: DiaHorarioResponse?, esHoy: Boolean, elegido: Boolean, onClick: () -> Unit) {
    val primario = MaterialTheme.colorScheme.primary
    val fondo = when {
        elegido -> primario
        // Colores fijos con buen contraste: el acento del gimnasio puede ser muy oscuro.
        dia?.estado == "CERRADO" -> PaletaMovil.Error.copy(alpha = 0.22f)
        else -> Color.Transparent
    }
    val numero = calendarioDe(iso).get(Calendar.DAY_OF_MONTH)
    val interaccion = remember { MutableInteractionSource() }
    Box(
        Modifier.fillMaxSize().clip(CircleShape).background(fondo)
            // Hoy lleva un aro del color del gimnasio.
            .then(if (esHoy && !elegido) Modifier.border(1.5.dp, PaletaMovil.Texto.copy(alpha = 0.75f), CircleShape) else Modifier)
            .escalaAlPresionar(interaccion)
            .clickable(interactionSource = interaccion, indication = null, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${tituloFecha(iso)}: ${mensajeDia(dia, esHoy).lowercase()}" },
        contentAlignment = Alignment.Center
    ) {
        Text(numero.toString(), color = when {
            elegido -> PaletaMovil.Texto
            dia?.estado == "SIN_HORARIO" || dia == null -> PaletaMovil.TextoFuturo
            else -> PaletaMovil.Texto
        }, fontSize = 13.sp, fontWeight = if (esHoy) FontWeight.Bold else FontWeight.Normal)
        if (dia?.especial == true) {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp).size(5.dp).clip(CircleShape).background(PaletaMovil.Ambar))
        }
    }
}

/** Los 12 meses del año en una cuadrícula de 3 columnas, como el selector de Android. */
@Composable
private fun SelectorMeses(anio: Int, mesElegido: Int, esteAnio: Boolean, onElegir: (Int) -> Unit) {
    val primario = MaterialTheme.colorScheme.primary
    val mesActual = remember { Calendar.getInstance().get(Calendar.MONTH) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        MESES_CORTOS_HORARIO.toList().chunked(3).forEachIndexed { fila, meses ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                meses.forEachIndexed { columna, corto ->
                    val m = fila * 3 + columna
                    val elegido = m == mesElegido
                    Box(
                        Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(23.dp))
                            .background(if (elegido) primario else Color.Transparent)
                            .then(if (esteAnio && m == mesActual && !elegido) Modifier.border(1.dp, PaletaMovil.Texto.copy(alpha = 0.6f), RoundedCornerShape(23.dp)) else Modifier)
                            .clickable(role = Role.Button, onClickLabel = "Ver ${MESES_HORARIO[m]} de $anio") { onElegir(m) }
                            .semantics { contentDescription = "${MESES_HORARIO[m]} de $anio" },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(corto, color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = if (elegido) FontWeight.Bold else FontWeight.Normal)
                    }
                }
            }
        }
    }
}

@Composable
private fun Leyenda(color: Color, texto: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text(texto, color = PaletaMovil.TextoSecundario, fontSize = 11.sp, modifier = Modifier.padding(start = 5.dp))
    }
}

/** Tarjeta del inicio: cómo queda hoy; al tocarla abre el horario completo. */
@Composable
internal fun TarjetaHorarioHoy(onClick: () -> Unit, recarga: Int = 0, esperando: Boolean = false) {
    var dia by remember { mutableStateOf<DiaHorarioResponse?>(null) }
    var listo by remember { mutableStateOf(false) }
    LaunchedEffect(recarga, esperando) {
        if (esperando) return@LaunchedEffect
        val hoy = hoyIso()
        // Si la recarga falla se queda lo que ya se veía.
        try { RetrofitClient.apiService.horario(hoy, hoy).body()?.dias?.firstOrNull()?.let { dia = it } } catch (_: Exception) { }
        listo = true
    }
    val abierto = dia?.estado == "ABIERTO"
    val interaccion = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).escalaAlPresionar(interaccion).clip(RoundedCornerShape(16.dp))
            .background(PaletaMovil.Tarjeta)
            .clickable(interactionSource = interaccion, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Schedule, null, tint = if (abierto) PaletaMovil.Verde else PaletaMovil.Error, modifier = Modifier.size(21.dp))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text("Horario", color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(if (!listo) "Cargando…" else mensajeDia(dia, esHoy = true), color = PaletaMovil.TextoSecundario, fontSize = 12.sp, maxLines = 2)
            dia?.nota?.let { Text(it, color = PaletaMovil.Ambar, fontSize = 12.sp, maxLines = 1) }
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = PaletaMovil.TextoSecundario, modifier = Modifier.size(16.dp))
    }
}
