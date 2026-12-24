package com.saasgym.app.ui.screen

import androidx.compose.runtime.ReadOnlyComposable
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.delay
import java.io.File
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

// Piezas compartidas por "Comidas" y "Mi objetivo". Son dos funciones separadas: aquí solo
// vive lo visual y la cámara, nada de la lógica de cada una.

/** Número escrito por el socio (acepta coma decimal); null si está vacío o no es número. */
internal fun leerNumero(texto: String): Double? = texto.trim().replace(',', '.').toDoubleOrNull()

internal fun numeroCorto(valor: Double?): String =
    if (valor == null) "—" else if (valor % 1.0 == 0.0) valor.toInt().toString() else String.format(Locale.ROOT, "%.1f", valor)

/**
 * Color de la barra de calorías: verde al empezar el día, amarillo a medio camino y rojo al
 * llegar a la meta (o pasarse). [fraccion] es consumido / meta.
 */
@Composable @ReadOnlyComposable
internal fun colorProgreso(fraccion: Float): Color =
    mezclaProgreso(fraccion, PaletaMovil.Verde, PaletaMovil.Ambar, PaletaMovil.Error)

/** De verde (0) a ámbar (0.5) y rojo (1); fuera de rango se recorta. */
internal fun mezclaProgreso(fraccion: Float, verde: Color, ambar: Color, rojo: Color): Color {
    val f = if (fraccion.isNaN()) 0f else fraccion.coerceIn(0f, 1f)
    return if (f < 0.5f) lerp(verde, ambar, f / 0.5f) else lerp(ambar, rojo, (f - 0.5f) / 0.5f)
}

// ─── Cámara ─────────────────────────────────────────────────────────────────

/**
 * Abre la cámara y entrega la foto a [onFoto]. Solo cámara, sin galería: el resultado tiene
 * que salir de una foto tomada en ese momento. Se guarda en la caché (rutas_fotos.xml) a
 * resolución completa y se borra apenas se envía.
 */
@Composable
internal fun rememberCamara(onFoto: (Uri) -> Unit, onError: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    // Saveable: si Android recrea la pantalla mientras la cámara está abierta, la foto no se pierde.
    var pendiente by rememberSaveable { mutableStateOf<Uri?>(null) }
    val camara = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = pendiente
        pendiente = null
        if (ok && uri != null) onFoto(uri) else uri?.let { borrarFotoTemporal(context, it) }
    }
    fun abrir() {
        try {
            val carpeta = File(context.cacheDir, "fotos").apply { mkdirs() }
            val archivo = File.createTempFile("foto-", ".jpg", carpeta)
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fotos", archivo)
            pendiente = uri
            camara.launch(uri)
        } catch (_: Exception) {
            onError("No se pudo abrir la cámara.")
        }
    }
    val permiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido) abrir() else onError("Necesitamos la cámara para analizar tu foto. Actívala en los permisos de la app.")
    }
    return remember(camara, permiso) {
        {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) abrir()
            else permiso.launch(Manifest.permission.CAMERA)
        }
    }
}

/** Borra la foto de la caché de la app; nunca queda guardada en el teléfono. */
internal fun borrarFotoTemporal(context: Context, uri: Uri) {
    if (uri.authority == "${context.packageName}.fotos") {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }
}

@Composable
internal fun Privacidad() {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Rounded.Lock, null, tint = PaletaMovil.TextoSecundario, modifier = Modifier.size(13.dp))
        Spacer(Modifier.width(6.dp))
        Text("No guardamos tu foto, solo el resultado", color = PaletaMovil.TextoSecundario, fontSize = 11.sp)
    }
}

// ─── Piezas pequeñas ────────────────────────────────────────────────────────

@Composable
internal fun Tarjeta(contenido: @Composable () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = PaletaMovil.Tarjeta, border = BorderStroke(1.dp, PaletaMovil.Borde)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) { contenido() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Grupo(titulo: String, opciones: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(titulo, color = PaletaMovil.TextoSecundario, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { opciones() }
    }
}

@Composable
internal fun Pildora(texto: String, seleccionada: Boolean, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (seleccionada) MaterialTheme.colorScheme.primary else PaletaMovil.TarjetaOscura,
        border = BorderStroke(1.dp, if (seleccionada) MaterialTheme.colorScheme.primary else PaletaMovil.Borde),
        modifier = Modifier.heightIn(min = 40.dp).semantics { role = Role.RadioButton; selected = seleccionada }
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(texto, color = if (seleccionada) MaterialTheme.colorScheme.onPrimary else PaletaMovil.Texto,
                fontSize = 13.sp, fontWeight = if (seleccionada) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
        }
    }
}

@Composable
internal fun Insignia(texto: String, color: Color = MaterialTheme.colorScheme.primary) {
    Surface(color = color.copy(alpha = 0.15f), shape = CircleShape) {
        Text(texto, color = color, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
internal fun CampoNumero(etiqueta: String, valor: String, onCambio: (String) -> Unit, modifier: Modifier, decimal: Boolean = true) {
    OutlinedTextField(
        value = valor,
        onValueChange = { nuevo -> onCambio(nuevo.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.take(6)) },
        label = { Text(etiqueta, fontSize = 12.sp) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        modifier = modifier,
        colors = coloresCampo()
    )
}

@Composable
internal fun coloresCampo() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = PaletaMovil.Texto, unfocusedTextColor = PaletaMovil.Texto,
    focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = PaletaMovil.Borde,
    focusedLabelColor = MaterialTheme.colorScheme.primary, unfocusedLabelColor = PaletaMovil.TextoSecundario,
    cursorColor = MaterialTheme.colorScheme.primary
)

@Composable
internal fun Macro(nombre: String, valor: String) {
    Column {
        Text(valor, color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Text(nombre, color = PaletaMovil.TextoSecundario, fontSize = 11.sp)
    }
}

@Composable
internal fun Mensaje(texto: String, esError: Boolean) {
    val color = if (esError) PaletaMovil.Error else PaletaMovil.Ambar
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = color.copy(alpha = 0.10f), border = BorderStroke(1.dp, color.copy(alpha = 0.3f))) {
        Text(texto, color = color, fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(12.dp))
    }
}

@Composable
internal fun Descargo(texto: String) {
    Text(texto, color = PaletaMovil.TextoSecundario, fontSize = 11.sp, lineHeight = 15.sp)
}

@Composable
internal fun Cargando(texto: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Text(texto, color = PaletaMovil.Texto, fontSize = 14.sp)
    }
}

@Composable
internal fun BotonPrincipal(texto: String, icono: ImageVector?, habilitado: Boolean = true, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = habilitado,
        modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
    ) {
        if (icono != null) {
            Icon(icono, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(texto, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

/** Acción secundaria (menos peso visual que [BotonPrincipal]). */
@Composable
internal fun BotonSecundario(texto: String, icono: ImageVector?, onClick: () -> Unit) {
    androidx.compose.material3.OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, PaletaMovil.Borde)
    ) {
        if (icono != null) {
            Icon(icono, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(texto, color = PaletaMovil.Texto, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

// ─── Fechas del calendario de comidas (Calendar: minSdk 24, sin java.time) ──

private val DIAS_CORTOS = arrayOf("Dom", "Lun", "Mar", "Mié", "Jue", "Vie", "Sáb")
private val DIAS_LARGOS = arrayOf("domingo", "lunes", "martes", "miércoles", "jueves", "viernes", "sábado")
private val MESES = arrayOf("enero", "febrero", "marzo", "abril", "mayo", "junio", "julio", "agosto",
    "septiembre", "octubre", "noviembre", "diciembre")

internal fun isoDe(c: Calendar): String = String.format(Locale.ROOT, "%04d-%02d-%02d",
    c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))

/**
 * Año, mes (1-12) y día de "aaaa-mm-dd" (también con hora: "aaaa-mm-ddThh:mm"). Null si la fecha
 * llega mal: antes una fecha rara de la API cerraba la app al dibujar la pantalla.
 */
internal fun partesIso(iso: String?): Triple<Int, Int, Int>? {
    val p = iso?.trim()?.take(10)?.split("-") ?: return null
    if (p.size != 3) return null
    val anio = p[0].toIntOrNull() ?: return null
    val mes = p[1].toIntOrNull()?.takeIf { it in 1..12 } ?: return null
    val dia = p[2].toIntOrNull()?.takeIf { it in 1..31 } ?: return null
    return Triple(anio, mes, dia)
}

/** El día de la fecha; si la fecha llega mal, hoy (nunca rompe la pantalla). */
internal fun calendarioDe(iso: String): Calendar = Calendar.getInstance().apply {
    val partes = partesIso(iso) ?: return@apply
    clear()
    set(partes.first, partes.second - 1, partes.third)
}

/** La zona con la que la API decide qué día es (`FechaNegocio`): «hoy» es el del gimnasio, no el del teléfono. */
internal val ZONA_GIMNASIO: TimeZone = TimeZone.getTimeZone("America/Managua")

/** El día del gimnasio en ese instante. */
internal fun diaDelGimnasio(instante: Long): String = isoDe(Calendar.getInstance(ZONA_GIMNASIO).apply { timeInMillis = instante })

internal fun hoyIso(): String = diaDelGimnasio(System.currentTimeMillis())

internal fun sumarDias(iso: String, dias: Int): String = isoDe(calendarioDe(iso).apply { add(Calendar.DAY_OF_MONTH, dias) })

/** Lunes de la semana de [iso]: la semana empieza en lunes. */
internal fun lunesDe(iso: String): String {
    val dia = calendarioDe(iso).get(Calendar.DAY_OF_WEEK)
    val atras = if (dia == Calendar.SUNDAY) 6 else dia - Calendar.MONDAY
    return sumarDias(iso, -atras)
}

internal fun semanaDe(iso: String): List<String> = lunesDe(iso).let { lunes -> (0..6).map { sumarDias(lunes, it) } }

internal fun diaCorto(iso: String): String = DIAS_CORTOS[calendarioDe(iso).get(Calendar.DAY_OF_WEEK) - 1]

internal fun numeroDia(iso: String): String = calendarioDe(iso).get(Calendar.DAY_OF_MONTH).toString()

/** «Hoy, 23 dic»: para donde no cabe el título completo. */
internal fun fechaBreve(iso: String, hoy: String = hoyIso()): String {
    val c = calendarioDe(iso)
    val diaMes = "${c.get(Calendar.DAY_OF_MONTH)} ${MESES[c.get(Calendar.MONTH)].take(3)}"
    return when (iso) {
        hoy -> "Hoy, $diaMes"
        sumarDias(hoy, -1) -> "Ayer, $diaMes"
        else -> "${diaCorto(iso)} $diaMes"
    }
}

/** "Hoy · sábado 19 de diciembre", "Ayer · viernes 18 de diciembre" o "Jueves 17 de diciembre". */
internal fun tituloFecha(iso: String, hoy: String = hoyIso()): String {
    val c = calendarioDe(iso)
    val texto = "${DIAS_LARGOS[c.get(Calendar.DAY_OF_WEEK) - 1]} ${c.get(Calendar.DAY_OF_MONTH)} de ${MESES[c.get(Calendar.MONTH)]}" +
        if (c.get(Calendar.YEAR) != calendarioDe(hoy).get(Calendar.YEAR)) " de ${c.get(Calendar.YEAR)}" else ""
    return when (iso) {
        hoy -> "Hoy · $texto"
        sumarDias(hoy, -1) -> "Ayer · $texto"
        else -> texto.replaceFirstChar { it.uppercase() }
    }
}

// ─── Movimiento ─────────────────────────────────────────────────────────────

/** Número que cuenta hasta su valor cuando cambia (calorías, metas). */
@Composable
internal fun NumeroAnimado(valor: Int, estilo: TextStyle, color: Color = PaletaMovil.Texto) {
    val animado by animateIntAsState(valor, tween(durationMillis = 700, easing = FastOutSlowInEasing), label = "numero")
    Text(animado.toString(), style = estilo, color = color)
}

/** Barra que se llena con resorte y pasa de verde a rojo al acercarse a la meta. */
@Composable
internal fun BarraAnimada(fraccion: Float, alto: Dp = 14.dp) {
    // Un valor inválido (meta en 0, dato roto) deja la barra vacía en vez de cerrar la app.
    val segura = if (fraccion.isNaN() || fraccion.isInfinite()) 0f else fraccion
    val ancho by animateFloatAsState(segura.coerceIn(0f, 1f), spring(dampingRatio = 0.8f, stiffness = 120f), label = "barra")
    val color by animateColorAsState(colorProgreso(segura), tween(600), label = "colorBarra")
    Box(Modifier.fillMaxWidth().height(alto).clip(RoundedCornerShape(alto / 2)).background(PaletaMovil.TarjetaOscura)) {
        if (ancho > 0.001f) {
            Box(Modifier.fillMaxWidth(ancho.coerceAtLeast(0.03f)).fillMaxHeight().clip(RoundedCornerShape(alto / 2)).background(color))
        }
    }
}

/** Entrada escalonada: cada bloque aparece deslizándose un poco después del anterior. */
@Composable
internal fun Entrada(indice: Int, contenido: @Composable () -> Unit) {
    val estado = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) {
        delay(60L * indice)
        estado.targetState = true
    }
    AnimatedVisibility(visibleState = estado, enter = fadeIn(tween(350)) + slideInVertically(tween(350)) { it / 6 }) { contenido() }
}

/**
 * Panel con divulgación progresiva: siempre se ve el título y un resumen de una línea; el
 * detalle se abre con una animación. Es el único patrón de panel de estas pantallas.
 */
@Composable
internal fun PanelPlegable(
    titulo: String,
    resumen: String?,
    icono: ImageVector,
    abiertoAlInicio: Boolean = false,
    contenido: @Composable () -> Unit
) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = PaletaMovil.Tarjeta, border = BorderStroke(1.dp, PaletaMovil.Borde)) {
        FilaPlegable(titulo, resumen, icono, abiertoAlInicio, contenido)
    }
}

/** Grupo de [FilaPlegable] en una sola tarjeta, separadas por líneas: menos cajas sueltas. */
@Composable
internal fun GrupoPlegable(titulo: String? = null, filas: List<@Composable () -> Unit>) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp), color = PaletaMovil.Tarjeta, border = BorderStroke(1.dp, PaletaMovil.Borde)) {
        Column {
            titulo?.let {
                Text(it, color = PaletaMovil.TextoSecundario, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp))
            }
            filas.forEachIndexed { i, fila ->
                if (i > 0) Box(Modifier.padding(horizontal = 18.dp).fillMaxWidth().height(1.dp).background(PaletaMovil.Borde))
                fila()
            }
        }
    }
}

/** Fila con título y resumen de una línea; el detalle se abre con animación. */
@Composable
internal fun FilaPlegable(
    titulo: String,
    resumen: String?,
    icono: ImageVector,
    abiertoAlInicio: Boolean = false,
    contenido: @Composable () -> Unit
) {
    var abierto by rememberSaveable(titulo) { mutableStateOf(abiertoAlInicio) }
    val giro by animateFloatAsState(if (abierto) 180f else 0f, tween(250), label = "giro")
    Column(
        Modifier.fillMaxWidth().clickable { abierto = !abierto }
            .semantics { stateDescription = if (abierto) "Abierto" else "Cerrado" }
            .padding(horizontal = 18.dp, vertical = 16.dp).animateContentSize()
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(38.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) {
                Icon(icono, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(titulo, color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (!resumen.isNullOrBlank()) Text(resumen, color = PaletaMovil.TextoSecundario, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.ExpandMore, if (abierto) "Cerrar" else "Abrir", tint = PaletaMovil.TextoSecundario, modifier = Modifier.rotate(giro))
        }
        AnimatedVisibility(visible = abierto, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { contenido() }
        }
    }
}

private val MESES_CORTOS_FECHA = arrayOf("ENE", "FEB", "MAR", "ABR", "MAY", "JUN", "JUL", "AGO", "SEP", "OCT", "NOV", "DIC")

/** Cuadro de fecha (mes corto arriba, número del día abajo). El mismo en Avisos, Progreso... */
@Composable
internal fun CuadroFecha(iso: String, resaltado: Boolean = false) {
    val c = calendarioDe(iso)
    Surface(shape = RoundedCornerShape(12.dp), color = if (resaltado) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else PaletaMovil.Tarjeta,
        border = BorderStroke(1.dp, if (resaltado) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f) else PaletaMovil.Borde)) {
        Column(Modifier.width(52.dp).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(MESES_CORTOS_FECHA[c.get(Calendar.MONTH)], color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(numeroDia(iso), color = PaletaMovil.Texto, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/** "14–20 dic" o "28 dic – 3 ene": rango corto de una semana. */
internal fun rangoSemana(lunes: String): String {
    val domingo = sumarDias(lunes, 6)
    val mesL = MESES_CORTOS_FECHA[calendarioDe(lunes).get(Calendar.MONTH)].lowercase(Locale.ROOT)
    val mesD = MESES_CORTOS_FECHA[calendarioDe(domingo).get(Calendar.MONTH)].lowercase(Locale.ROOT)
    return if (mesL == mesD) "${numeroDia(lunes)}–${numeroDia(domingo)} $mesD" else "${numeroDia(lunes)} $mesL – ${numeroDia(domingo)} $mesD"
}

/** Píldora suave de estado (verde bien, ámbar a vigilar, rojo alto), siempre con texto. */
@Composable
internal fun EstadoSuave(texto: String, color: Color) {
    Surface(shape = CircleShape, color = color.copy(alpha = 0.14f)) {
        Text(texto, color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

/** Dato grande con su etiqueta, para los resúmenes (peso, grasa...). */
@Composable
internal fun DatoGrande(valor: String, etiqueta: String, modifier: Modifier = Modifier, color: Color = PaletaMovil.Texto) {
    Column(modifier) {
        Text(valor, color = color, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text(etiqueta, color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
    }
}

/** Fila etiqueta → valor dentro de un panel abierto. */
@Composable
internal fun FilaDato(etiqueta: String, valor: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(etiqueta, color = PaletaMovil.TextoSecundario, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text(valor, color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}
