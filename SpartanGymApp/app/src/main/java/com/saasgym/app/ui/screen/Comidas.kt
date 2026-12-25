package com.saasgym.app.ui.screen

import com.saasgym.app.network.SaasGymApi
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.AnalizarComidaRequest
import com.saasgym.app.network.ComidaRegistradaResponse
import com.saasgym.app.network.DiaComidasResponse
import com.saasgym.app.network.IngredientePropuesto
import com.saasgym.app.network.IngredienteRequest
import com.saasgym.app.network.PropuestaComidaResponse
import com.saasgym.app.network.RegistrarComidaRequest
import com.saasgym.app.network.ResumenDiaComidasResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.mensajeDeError
import com.saasgym.app.ui.theme.FuenteTitulo
import com.saasgym.app.util.prepararFotoParaAnalisis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/** Días hacia atrás en los que se pueden registrar comidas (igual que el servidor). */
internal const val DIAS_ATRAS_PERMITIDOS = 30

// ─── Cálculo en vivo (lo mismo que hace el servidor con USDA, para ver el total al escribir) ──

/** Ingrediente propuesto con lo que el socio escribe en su campo. */
internal data class IngredienteEditable(val propuesto: IngredientePropuesto, val texto: String)

internal fun esPorUnidad(i: IngredientePropuesto) = i.unidad == "UNIDAD" && (i.gramosPorUnidad ?: 0.0) >= 1.0

/** Valor inicial del campo: la estimación de la foto, en gramos si la pesó o en piezas si no. */
internal fun textoInicial(i: IngredientePropuesto, pesada: Boolean): String {
    val cantidad = i.cantidadEstimada ?: 0.0
    val valor = if (pesada && esPorUnidad(i)) cantidad * (i.gramosPorUnidad ?: 0.0) else cantidad
    return if (valor <= 0) "" else numeroCorto(valor.roundToInt().toDouble())
}

/** Gramos que representa lo escrito; null si el campo no es un número válido. */
internal fun gramosDe(e: IngredienteEditable, pesada: Boolean): Double? {
    val n = leerNumero(e.texto) ?: return null
    if (n <= 0) return null
    return if (!pesada && esPorUnidad(e.propuesto)) n * (e.propuesto.gramosPorUnidad ?: 0.0) else n
}

internal fun kcalDe(e: IngredienteEditable, pesada: Boolean): Double =
    (gramosDe(e, pesada) ?: 0.0) * (e.propuesto.kcal100g ?: 0.0) / 100.0

internal fun preguntaDe(i: IngredientePropuesto, pesada: Boolean): String =
    if (pesada) "¿Cuántos gramos de ${i.nombre.orEmpty().replaceFirstChar { it.lowercase() }}?"
    else i.pregunta ?: if (esPorUnidad(i)) "¿Cuántas piezas?" else "¿Cuántos gramos?"

internal fun aPedido(e: IngredienteEditable, pesada: Boolean): IngredienteRequest {
    val p = e.propuesto
    val porUnidad = !pesada && esPorUnidad(p)
    return IngredienteRequest(
        nombre = p.nombre.orEmpty(), nombreIngles = p.nombreIngles,
        unidad = if (porUnidad) "UNIDAD" else "G",
        cantidad = leerNumero(e.texto) ?: 0.0,
        gramosPorUnidad = if (porUnidad) p.gramosPorUnidad else null,
        kcal100g = p.kcal100g, proteina100g = p.proteina100g,
        carbohidratos100g = p.carbohidratos100g, grasas100g = p.grasas100g
    )
}

/** "2026-12-19T20:15:30" → "20:15". */
internal fun horaCorta(fechaHora: String?): String = fechaHora?.substringAfter('T', "")?.take(5).orEmpty()

/** Se puede elegir hoy y hasta [DIAS_ATRAS_PERMITIDOS] días atrás; nunca el futuro. */
internal fun diaElegible(iso: String, hoy: String = hoyIso()): Boolean = iso <= hoy && iso >= sumarDias(hoy, -DIAS_ATRAS_PERMITIDOS)

// ─── Pantalla ───────────────────────────────────────────────────────────────

/**
 * Comidas: se elige el día en la tira semanal (o en el calendario) y todo lo que se registra
 * se guarda solo en esa fecha. Foto del plato → la IA lo nombra y separa los ingredientes →
 * el socio dice si lo pesó o cuánto echó → calorías con USDA. La barra del día va de verde
 * a rojo hasta la meta del objetivo; si se pasa, muestra el excedente en grasa.
 */
@Composable
internal fun ComidasUsuario(
    onVolver: () -> Unit,
    onIrAObjetivo: () -> Unit,
    fechaInicial: String? = null,
    planesConComidas: List<String> = emptyList(),
    onVerPlanes: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hoy = remember { hoyIso() }
    var fecha by rememberSaveable { mutableStateOf(fechaInicial?.takeIf { diaElegible(it, hoy) } ?: hoy) }
    val resumenes = remember { mutableStateMapOf<String, ResumenDiaComidasResponse>() }
    val dias = remember { mutableStateMapOf<String, DiaComidasResponse>() }
    var recarga by remember { mutableIntStateOf(0) }
    var analizando by remember { mutableStateOf(false) }
    var propuesta by remember { mutableStateOf<PropuestaComidaResponse?>(null) }
    var recien by remember { mutableStateOf<ComidaRegistradaResponse?>(null) }
    var mensaje by remember { mutableStateOf<String?>(null) }

    // El día elegido y su semana: el resumen detallado del día y las calorías de cada día de la tira.
    LaunchedEffect(fecha, recarga) {
        mensaje = null
        try {
            val semana = semanaDe(fecha)
            val r = RetrofitClient.apiService.comidasDelDia(fecha)
            if (r.isSuccessful) r.body()?.let { resumenes[fecha] = it }
            else mensaje = mensajeDeError(r.errorBody()?.string()) ?: motivoFallo(r.code())
            val d = RetrofitClient.apiService.diasDeComidas(semana.first(), semana.last())
            if (d.isSuccessful) d.body().orEmpty().forEach { dia -> dia.fecha?.let { dias[it] = dia } }
        } catch (_: Exception) {
            mensaje = motivoFallo(null)
        }
    }
    val resumen = resumenes[fecha]

    fun analizar(uri: Uri) {
        if (analizando) return
        analizando = true
        mensaje = null
        scope.launch {
            try {
                val dataUrl = try {
                    withContext(Dispatchers.IO) { prepararFotoParaAnalisis(context, uri) }
                } catch (_: Exception) {
                    mensaje = "No se pudo leer la foto. Tómala de nuevo."
                    return@launch
                }
                val r = RetrofitClient.apiService.analizarComida(AnalizarComidaRequest(dataUrl))
                val cuerpo = r.body()
                if (!r.isSuccessful || cuerpo == null) mensaje = mensajeDeError(r.errorBody()?.string()) ?: motivoFallo(r.code())
                else propuesta = cuerpo
            } catch (_: Exception) {
                mensaje = motivoFallo(null)
            } finally {
                borrarFotoTemporal(context, uri)
                analizando = false
            }
        }
    }
    val camara = rememberCamara(onFoto = ::analizar, onError = { mensaje = it })

    Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val actual = propuesta
        if (actual != null) {
            ConfirmarComida(
                propuesta = actual,
                fecha = fecha,
                metaKcal = resumen?.metaKcal,
                consumidasKcal = resumen?.consumidasKcal ?: 0,
                onCancelar = { propuesta = null },
                onRegistrada = { comida -> propuesta = null; recien = comida; recarga++ }
            )
            return@Column
        }

        BotonVolver(onVolver)
        SeccionHeader("Comidas", "Se guardan solas en el día que elijas")
        SelectorFecha(fecha, hoy, dias) { nueva -> if (nueva != fecha) { recien = null; fecha = nueva } }

        // El contenido del día se desliza hacia el lado al que se movió la fecha.
        AnimatedContent(
            targetState = fecha,
            transitionSpec = {
                val haciaAdelante = targetState > initialState
                (slideInHorizontally(tween(300)) { if (haciaAdelante) it / 3 else -it / 3 } + fadeIn(tween(300))) togetherWith
                    (slideOutHorizontally(tween(250)) { if (haciaAdelante) -it / 3 else it / 3 } + fadeOut(tween(200)))
            },
            label = "dia"
        ) { dia ->
            val delDia = resumenes[dia]
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Entrada(0) { BarraDelDia(delDia, onIrAObjetivo) }

                mensaje?.let { Mensaje(it, esError = true) }
                Entrada(1) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        when {
                            analizando -> Tarjeta { Cargando("Analizando tu comida…"); Privacidad() }
                            delDia?.incluidaEnPlan == false -> FuncionBloqueada("Comidas no está en tu plan", planesConComidas, onVerPlanes,
                                "Lo que ya guardaste lo puedes seguir viendo.".takeIf { delDia.comidas.orEmpty().isNotEmpty() })
                            delDia?.iaDisponible == false -> EstadoVacio("Análisis por foto no disponible", "Necesita la IA, que no está activa en tu gimnasio.")
                            else -> {
                                BotonPrincipal(if (dia == hoy) "Fotografiar mi comida" else "Agregar comida al ${diaCorto(dia).lowercase()} ${numeroDia(dia)}",
                                    Icons.Rounded.CameraAlt, onClick = camara)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Privacidad()
                                    Spacer(Modifier.weight(1f))
                                    delDia?.analisisRestantesHoy?.let { Text("$it análisis hoy", color = PaletaMovil.TextoSecundario, fontSize = 12.sp) }
                                }
                            }
                        }
                    }
                }

                AnimatedVisibility(visible = recien != null && recien?.fecha == dia, enter = fadeIn() + androidx.compose.animation.expandVertically()) {
                    recien?.let { c ->
                        AvisoExito("Guardado en ${tituloFecha(dia, hoy).substringBefore(" ·").lowercase()}: ${c.nombre} · ${c.caloriasKcal ?: 0} kcal" +
                            (c.aportePct?.let { " ($it % del día)" } ?: ""))
                    }
                }

                val comidas = delDia?.comidas.orEmpty().sortedByDescending { it.hora.orEmpty() }
                when {
                    delDia == null -> Cargando("Cargando el día…")
                    comidas.isEmpty() -> Tarjeta {
                        Text(if (dia == hoy) "Todavía no registras comidas hoy." else "No registraste comidas este día.",
                            color = PaletaMovil.TextoSuave, fontSize = 15.sp)
                    }
                    else -> {
                        Text("${comidas.size} ${if (comidas.size == 1) "comida" else "comidas"}", color = PaletaMovil.TextoSecundario,
                            fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        comidas.forEachIndexed { i, c ->
                            Entrada(i + 2) {
                                FilaComida(c, onEliminar = {
                                    scope.launch {
                                        try {
                                            val r = RetrofitClient.apiService.eliminarComida(c.id.orEmpty())
                                            if (r.isSuccessful) { if (recien?.id == c.id) recien = null; recarga++ }
                                            else mensaje = mensajeDeError(r.errorBody()?.string()) ?: motivoFallo(r.code())
                                        } catch (_: Exception) {
                                            mensaje = motivoFallo(null)
                                        }
                                    }
                                })
                            }
                        }
                    }
                }
                delDia?.descargo?.let { Descargo(it) }
            }
        }
    }
}

/**
 * Selector de día: la fecha completa arriba (tocarla abre el calendario), flechas para
 * cambiar de semana y la tira de 7 días con un punto de color según lo comido.
 */
@Composable
private fun SelectorFecha(fecha: String, hoy: String, dias: Map<String, DiaComidasResponse>, onElegir: (String) -> Unit) {
    val semana = semanaDe(fecha)
    val minimo = sumarDias(hoy, -DIAS_ATRAS_PERMITIDOS)
    var calendarioAbierto by remember { mutableStateOf(false) }
    fun abrirCalendario() { calendarioAbierto = true }
    if (calendarioAbierto) {
        CalendarioDialogo(fecha, hoy, onCerrar = { calendarioAbierto = false }) { elegido ->
            calendarioAbierto = false
            if (diaElegible(elegido, hoy)) onElegir(elegido)
        }
    }
    Surface(shape = RoundedCornerShape(18.dp), color = PaletaMovil.Tarjeta, border = BorderStroke(1.dp, PaletaMovil.Borde)) {
        Column(Modifier.padding(horizontal = 10.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onElegir(maxOf(sumarDias(fecha, -7), minimo)) }, enabled = semana.first() > minimo) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Semana anterior", tint = if (semana.first() > minimo) PaletaMovil.Texto else PaletaMovil.TextoFuturo)
                }
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClick = ::abrirCalendario).padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.CalendarMonth, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    AnimatedContent(targetState = fechaBreve(fecha, hoy), transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "titulo") {
                        Text(it, color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                IconButton(onClick = { onElegir(minOf(sumarDias(fecha, 7), hoy)) }, enabled = semana.last() < hoy) {
                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Semana siguiente", tint = if (semana.last() < hoy) PaletaMovil.Texto else PaletaMovil.TextoFuturo)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                semana.forEach { d -> CeldaDia(d, d == fecha, d == hoy, diaElegible(d, hoy), dias[d], Modifier.weight(1f)) { onElegir(d) } }
            }
        }
    }
}

/** Milisegundos UTC del día (el selector de Material 3 trabaja en UTC). */
internal fun utcDe(iso: String): Long = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply {
    val partes = partesIso(iso) ?: return@apply
    clear()
    set(partes.first, partes.second - 1, partes.third)
}.timeInMillis

internal fun isoDeUtc(millis: Long): String = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).let {
    it.timeInMillis = millis
    String.format(java.util.Locale.ROOT, "%04d-%02d-%02d", it.get(java.util.Calendar.YEAR), it.get(java.util.Calendar.MONTH) + 1, it.get(java.util.Calendar.DAY_OF_MONTH))
}

/** Calendario completo con los colores de la app: solo deja elegir hoy y los últimos 30 días. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun CalendarioDialogo(fecha: String, hoy: String, onCerrar: () -> Unit, onElegir: (String) -> Unit) {
    val acento = MaterialTheme.colorScheme.primary
    val estado = androidx.compose.material3.rememberDatePickerState(
        initialSelectedDateMillis = utcDe(fecha),
        selectableDates = object : androidx.compose.material3.SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = diaElegible(isoDeUtc(utcTimeMillis), hoy)
            override fun isSelectableYear(year: Int) = year <= calendarioDe(hoy).get(java.util.Calendar.YEAR)
        }
    )
    val colores = androidx.compose.material3.DatePickerDefaults.colors(
        containerColor = PaletaMovil.Tarjeta,
        titleContentColor = PaletaMovil.TextoSecundario,
        headlineContentColor = PaletaMovil.Texto,
        weekdayContentColor = PaletaMovil.TextoSecundario,
        navigationContentColor = PaletaMovil.Texto,
        yearContentColor = PaletaMovil.Texto,
        currentYearContentColor = acento,
        selectedYearContainerColor = acento,
        dayContentColor = PaletaMovil.Texto,
        disabledDayContentColor = PaletaMovil.Borde,
        selectedDayContainerColor = acento,
        selectedDayContentColor = PaletaMovil.Texto,
        todayContentColor = acento,
        todayDateBorderColor = acento,
        dividerColor = PaletaMovil.Borde
    )
    androidx.compose.material3.DatePickerDialog(
        onDismissRequest = onCerrar,
        confirmButton = {
            TextButton(onClick = { estado.selectedDateMillis?.let { onElegir(isoDeUtc(it)) } ?: onCerrar() }) {
                Text("Ver este día", color = acento, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onCerrar) { Text("Cancelar", color = PaletaMovil.TextoSecundario) } },
        colors = colores
    ) {
        androidx.compose.material3.DatePicker(
            state = estado,
            colors = colores,
            showModeToggle = false,
            title = { Text("Elige el día", color = PaletaMovil.TextoSecundario, modifier = Modifier.padding(start = 24.dp, top = 16.dp)) },
            headline = {
                Text(estado.selectedDateMillis?.let { tituloFecha(isoDeUtc(it), hoy) } ?: "", color = PaletaMovil.Texto, fontSize = 22.sp,
                    fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 24.dp, end = 12.dp, bottom = 12.dp))
            }
        )
    }
}

@Composable
private fun CeldaDia(iso: String, elegido: Boolean, esHoy: Boolean, habilitado: Boolean, dia: DiaComidasResponse?, modifier: Modifier, onClick: () -> Unit) {
    val acento = MaterialTheme.colorScheme.primary
    val fondo by animateColorAsState(if (elegido) acento else Color.Transparent, tween(250), label = "fondoDia")
    val comidas = dia?.comidas ?: 0
    Column(
        modifier.padding(horizontal = 3.dp).clip(RoundedCornerShape(14.dp)).background(fondo)
            .clickable(enabled = habilitado, onClick = onClick).padding(vertical = 8.dp)
            .semantics(mergeDescendants = true) {
                selected = elegido
                contentDescription = "${tituloFecha(iso)}, " + if (comidas == 0) "sin comidas" else "$comidas comidas, ${dia?.caloriasKcal ?: 0} kcal"
            },
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val colorTexto = when {
            elegido -> PaletaMovil.Texto
            !habilitado -> PaletaMovil.TextoFuturo
            else -> PaletaMovil.TextoSecundario
        }
        Text(diaCorto(iso), color = colorTexto, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(numeroDia(iso), color = if (habilitado) PaletaMovil.Texto else PaletaMovil.TextoFuturo, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        // Punto: gris si no hay comidas; de verde a rojo según el % de la meta.
        val punto = when {
            comidas == 0 -> if (esHoy && !elegido) acento else Color.Transparent
            else -> colorProgreso((dia?.porcentaje ?: 50) / 100f)
        }
        Box(Modifier.size(7.dp).clip(CircleShape).background(if (elegido && comidas > 0) PaletaMovil.Texto else punto))
    }
}

@Composable
private fun AvisoExito(texto: String) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = PaletaMovil.Verde.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, PaletaMovil.Verde.copy(alpha = 0.35f))) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CheckCircle, null, tint = PaletaMovil.Verde, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(texto, color = PaletaMovil.Verde, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Sin IA no se pueden agregar comidas: la entrada solo se ofrece si ya hay alguna guardada que
 * ver (la API deja consultar unos dos meses). Si no se puede saber, se ofrece.
 */
internal suspend fun hayComidasQueMostrar(api: SaasGymApi, hoy: String = hoyIso()): Boolean = try {
    val dia = api.comidasDelDia(null).body()
    if (dia == null || dia.iaDisponible != false) true
    else api.diasDeComidas(sumarDias(hoy, -61), hoy).body()?.any { (it.comidas ?: 0) > 0 } ?: true
} catch (e: kotlinx.coroutines.CancellationException) {
    throw e
} catch (_: Exception) {
    true
}

/** Barra del día: se llena de verde a rojo hasta la meta. Pasada la meta, el excedente. */
@Composable
internal fun BarraDelDia(r: ResumenDiaComidasResponse?, onIrAObjetivo: () -> Unit) {
    val meta = r?.metaKcal
    val consumidas = r?.consumidasKcal ?: 0
    val fraccion = if (meta != null && meta > 0) consumidas.toFloat() / meta else 0f
    Tarjeta {
        Row(verticalAlignment = Alignment.Bottom) {
            NumeroAnimado(consumidas, TextStyle(fontSize = 38.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold))
            Spacer(Modifier.width(6.dp))
            Text(if (meta != null) "de ${kcalAprox(meta)}" else "kcal", color = PaletaMovil.TextoSecundario, fontSize = 15.sp, modifier = Modifier.padding(bottom = 8.dp))
            Spacer(Modifier.weight(1f))
            r?.porcentaje?.let {
                val color by animateColorAsState(colorProgreso(it / 100f), tween(600), label = "pct")
                Text("$it %", color = color, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(bottom = 8.dp))
            }
        }
        BarraAnimada(fraccion)
        when {
            meta == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sin meta todavía.", color = PaletaMovil.TextoSecundario, fontSize = 14.sp, modifier = Modifier.weight(1f))
                Text("Registrar mi objetivo", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onIrAObjetivo).padding(8.dp))
            }
            (r.excedenteKcal ?: 0) > 0 -> Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.WarningAmber, null, tint = PaletaMovil.Error, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Te pasaste ${kcalAprox(r.excedenteKcal ?: 0)} ≈ ${numeroCorto(r.grasaExcedenteG)} g de grasa si no lo compensas.",
                    color = PaletaMovil.Error, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
            else -> Text("Te quedan ${kcalAprox(abs(r.restantesKcal ?: 0))}", color = PaletaMovil.TextoSuave, fontSize = 14.sp)
        }
        if (meta != null) {
            AvisoEstimacion()
            // Los macros van plegados: lo importante a la vista es la barra.
            var macros by rememberSaveable { mutableStateOf(false) }
            Text(if (macros) "Ocultar macros" else "Ver proteína, carbos y grasas", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp,
                fontWeight = FontWeight.Bold, modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { macros = !macros }.padding(vertical = 6.dp))
            AnimatedVisibility(visible = macros, enter = fadeIn() + androidx.compose.animation.expandVertically(),
                exit = fadeOut() + androidx.compose.animation.shrinkVertically()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MacroBarra("Proteína", r.proteinaG ?: 0.0, r.metaProteinaG)
                    MacroBarra("Carbohidratos", r.carbohidratosG ?: 0.0, r.metaCarbohidratosG)
                    MacroBarra("Grasas", r.grasasG ?: 0.0, r.metaGrasasG)
                }
            }
        }
    }
}

@Composable
private fun MacroBarra(nombre: String, consumido: Double, meta: Int?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row {
            Text(nombre, color = PaletaMovil.TextoSuave, fontSize = 13.sp, modifier = Modifier.weight(1f))
            Text("${numeroCorto(consumido)} g de ${gramosAprox(meta)}", color = PaletaMovil.Texto, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        BarraAnimada(if (meta != null && meta > 0) (consumido / meta).toFloat() else 0f, alto = 6.dp)
    }
}

@Composable
private fun FilaComida(c: ComidaRegistradaResponse, onEliminar: () -> Unit) {
    var abierta by rememberSaveable(c.id) { mutableStateOf(false) }
    var confirmar by remember(c.id) { mutableStateOf(false) }
    Surface(
        onClick = { abierta = !abierta },
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp), color = PaletaMovil.TarjetaOscura, border = BorderStroke(1.dp, PaletaMovil.Borde)
    ) {
        Column(Modifier.padding(14.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.Restaurant, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(c.nombre ?: "Comida", color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(horaCorta(c.hora).ifBlank { null }, c.aportePct?.let { "$it % del día" }, if (c.pesada == true) "pesada" else null)
                        .joinToString(" · "), color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
                }
                Text("${c.caloriasKcal ?: 0} kcal", color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            AnimatedVisibility(visible = abierta) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    c.ingredientes.orEmpty().forEach { i ->
                        Row {
                            Text("${i.nombre} · ${numeroCorto(i.cantidad)}${if (i.unidad == "UNIDAD") " u." else " g"}",
                                color = PaletaMovil.TextoSuave, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text("${(i.caloriasKcal ?: 0.0).roundToInt()} kcal" + if (i.fuente == "ESTIMADO") " *" else "",
                                color = PaletaMovil.TextoSecundario, fontSize = 14.sp)
                        }
                    }
                    if (c.ingredientes.orEmpty().any { it.fuente == "ESTIMADO" }) {
                        Text("* Estimado: el alimento no está en USDA", color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
                    }
                    TextButton(onClick = { confirmar = true }) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = PaletaMovil.Error, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Quitar del día", color = PaletaMovil.Error, fontSize = 14.sp)
                    }
                }
            }
        }
    }
    if (confirmar) {
        AlertDialog(
            onDismissRequest = { confirmar = false },
            icon = { Icon(Icons.Rounded.WarningAmber, null, tint = PaletaMovil.Error) },
            title = { Text("¿Quitar ${c.nombre}?", color = PaletaMovil.Texto) },
            text = { Text("Se descontarán ${c.caloriasKcal ?: 0} kcal de ese día.", color = PaletaMovil.TextoSecundario) },
            confirmButton = { TextButton(onClick = { confirmar = false; onEliminar() }) { Text("Quitar", color = PaletaMovil.Error, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirmar = false }) { Text("Cancelar", color = PaletaMovil.TextoSecundario) } },
            containerColor = PaletaMovil.Campo
        )
    }
}

// ─── Confirmar lo que se comió ──────────────────────────────────────────────

@Composable
private fun ConfirmarComida(
    propuesta: PropuestaComidaResponse,
    fecha: String,
    metaKcal: Int?,
    consumidasKcal: Int,
    onCancelar: () -> Unit,
    onRegistrada: (ComidaRegistradaResponse) -> Unit
) {
    val scope = rememberCoroutineScope()
    var nombre by remember(propuesta) { mutableStateOf(propuesta.nombreSugerido.orEmpty()) }
    var pesada by remember(propuesta) { mutableStateOf<Boolean?>(null) }
    val ingredientes = remember(propuesta) { mutableStateListOf<IngredienteEditable>() }
    var guardando by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    // Atrás del teléfono vuelve al diario en vez de salir de Comidas.
    BackHandler(enabled = !guardando) { onCancelar() }

    fun elegir(modo: Boolean) {
        pesada = modo
        ingredientes.clear()
        propuesta.ingredientes.orEmpty().forEach { ingredientes.add(IngredienteEditable(it, textoInicial(it, modo))) }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Lo que analizamos", color = PaletaMovil.Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Se guardará en: ${tituloFecha(fecha)}", color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
        }
        IconButton(onClick = onCancelar) { Icon(Icons.Rounded.Close, "Cancelar", tint = PaletaMovil.TextoSecundario) }
    }
    Entrada(0) {
        Tarjeta {
            Text("Nombre sugerido", color = PaletaMovil.TextoSecundario, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            OutlinedTextField(value = nombre, onValueChange = { nombre = it.take(120) }, singleLine = true,
                modifier = Modifier.fillMaxWidth(), colors = coloresCampo())
            if (propuesta.confianza == "BAJA") Text("La foto no era muy clara: revisa los ingredientes.", color = PaletaMovil.Ambar, fontSize = 13.sp)
            Text(propuesta.ingredientes.orEmpty().joinToString(" · ") { it.nombre.orEmpty() }, color = PaletaMovil.TextoSuave, fontSize = 14.sp)
        }
    }

    Entrada(1) {
        Tarjeta {
            Text("¿Pesaste tu comida?", color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pildora("Sí, la pesé", pesada == true) { elegir(true) }
                Pildora("No, aproximado", pesada == false) { elegir(false) }
            }
            Text(
                when (pesada) {
                    true -> "Escribe los gramos de cada ingrediente."
                    false -> "Dinos cuánto echaste: gramos o piezas."
                    null -> "Así calculamos con las cantidades reales."
                },
                color = PaletaMovil.TextoSecundario, fontSize = 13.sp
            )
        }
    }

    val modo = pesada ?: return
    ingredientes.forEachIndexed { indice, e ->
        val porUnidad = !modo && esPorUnidad(e.propuesto)
        Entrada(indice + 2) {
            Tarjeta {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.propuesto.nombre.orEmpty(), color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(preguntaDe(e.propuesto, modo), color = PaletaMovil.TextoSuave, fontSize = 14.sp)
                    }
                    if (ingredientes.size > 1) {
                        IconButton(onClick = { ingredientes.removeAt(indice) }) { Icon(Icons.Rounded.Close, "Quitar ${e.propuesto.nombre}", tint = PaletaMovil.TextoSecundario) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CampoNumero(if (porUnidad) "Piezas" else "Gramos", e.texto, { ingredientes[indice] = e.copy(texto = it) },
                        Modifier.weight(1f), decimal = !porUnidad)
                    Spacer(Modifier.width(12.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        NumeroAnimado(kcalDe(e, modo).roundToInt(), TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold))
                        Text(if (e.propuesto.fuente == "USDA") "kcal · USDA" else "kcal · estimado", color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
                    }
                }
                if (porUnidad) Text("1 pieza ≈ ${numeroCorto(e.propuesto.gramosPorUnidad)} g", color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
            }
        }
    }

    val total = ingredientes.sumOf { kcalDe(it, modo) }.roundToInt()
    Tarjeta {
        Row(verticalAlignment = Alignment.Bottom) {
            NumeroAnimado(total, TextStyle(fontSize = 32.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold))
            Spacer(Modifier.width(6.dp))
            Text("kcal en esta comida", color = PaletaMovil.TextoSecundario, fontSize = 14.sp, modifier = Modifier.padding(bottom = 6.dp))
        }
        if (metaKcal != null && metaKcal > 0) {
            val despues = consumidasKcal + total
            BarraAnimada(despues.toFloat() / metaKcal, alto = 8.dp)
            Text("Aporta ${(total * 100.0 / metaKcal).roundToInt()} % · ese día quedarías en $despues de ${kcalAprox(metaKcal)}",
                color = if (despues > metaKcal) PaletaMovil.Error else PaletaMovil.TextoSuave, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        }
    }

    error?.let { Mensaje(it, esError = true) }
    if (guardando) {
        Cargando("Guardando…")
    } else {
        BotonPrincipal("Guardar en ${tituloFecha(fecha).substringBefore(" ·").let { if (it.length > 12) "${diaCorto(fecha).lowercase()} ${numeroDia(fecha)}" else it.lowercase() }}", null) {
            val invalido = ingredientes.firstOrNull { gramosDe(it, modo) == null }
            when {
                nombre.isBlank() -> error = "Ponle un nombre a la comida."
                invalido != null -> error = "Falta la cantidad de ${invalido.propuesto.nombre.orEmpty().lowercase()}."
                else -> {
                    error = null
                    guardando = true
                    scope.launch {
                        try {
                            val r = RetrofitClient.apiService.registrarComida(
                                RegistrarComidaRequest(nombre.trim(), modo, true, ingredientes.map { aPedido(it, modo) }, fecha)
                            )
                            val cuerpo = r.body()
                            if (r.isSuccessful && cuerpo != null) onRegistrada(cuerpo)
                            else error = mensajeDeError(r.errorBody()?.string()) ?: motivoFallo(r.code())
                        } catch (_: Exception) {
                            error = motivoFallo(null)
                        } finally {
                            guardando = false
                        }
                    }
                }
            }
        }
    }
}
