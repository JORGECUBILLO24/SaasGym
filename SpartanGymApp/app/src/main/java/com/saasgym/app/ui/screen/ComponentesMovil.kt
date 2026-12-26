package com.saasgym.app.ui.screen

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import com.saasgym.app.entrenamiento.enUnidad
import kotlinx.coroutines.flow.flowOf
import com.saasgym.app.network.SessionStore
import com.saasgym.app.datos.DatosLocales
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.collectAsState
import com.saasgym.app.entrenamiento.Unidad
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.ui.components.escalaAlPresionar
import com.saasgym.app.ui.theme.FuenteTitulo
import com.saasgym.app.ui.theme.LocalModoOscuro

/**
 * Sistema visual de la app móvil, compartido por la pantalla del socio y la del entrenador.
 * Antes cada una tenía su propia paleta y sus propias piezas (barra inferior, encabezados,
 * errores), y se notaba que eran dos apps distintas.
 */
internal object PaletaMovil {
    // Cada color tiene versión oscura y clara: la app sigue el modo del teléfono. Los colores de
    // marca (acento) no van aquí: salen de la paleta elegida en la web (MaterialTheme.colorScheme).
    private val oscuro: Boolean @Composable @ReadOnlyComposable get() = LocalModoOscuro.current
    @Composable @ReadOnlyComposable private fun segun(oscuro: Color, claro: Color) = if (this.oscuro) oscuro else claro

    val Fondo: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF0A0A0A), Color(0xFFF4F5F7))
    /** Tarjetas y bloques principales. */
    val Tarjeta: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF1B1B20), Color(0xFFFFFFFF))
    /** Filas de listas sobre el fondo. */
    val TarjetaOscura: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF111111), Color(0xFFFFFFFF))
    val Campo: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF181818), Color(0xFFEEF0F3))
    val Borde: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF242424), Color(0xFFE2E4E9))
    /** Texto principal (títulos, valores). */
    val Texto: Color @Composable @ReadOnlyComposable get() = segun(Color.White, Color(0xFF16161A))
    val TextoSecundario: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF8A8A8A), Color(0xFF5F6370))
    val TextoSuave: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFFD0D0D6), Color(0xFF3A3D45))
    /** Texto apagado pero legible (días que aún no llegan): 3.3:1 sobre la tarjeta. */
    val TextoFuturo: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF6E6E76), Color(0xFF8E929B))
    val Verde: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF22C55E), Color(0xFF15803D))
    val VerdeFondo: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF0D2B18), Color(0xFFDCFCE7))
    val Ambar: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFFF5A524), Color(0xFFB45309))
    val Error: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFFFF8A8A), Color(0xFFC62828))
    val ErrorFondo: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF241719), Color(0xFFFDECEC))
    val ErrorBorde: Color @Composable @ReadOnlyComposable get() = segun(Color(0xFF6B252B), Color(0xFFF5B5B5))
    /** Texto sobre el acento de la web (botones de marca): siempre blanco. */
    val SobreAcento = Color.White
}

/**
 * Fondo teñido con el acento que se elige en la web (chips, avisos de marca). Sustituye a los
 * rojos oscuros fijos: con otra paleta quedaban rojos aunque el gimnasio fuera azul o verde.
 */
@Composable
internal fun tinteAcento(intensidad: Float = 0.12f, sobre: Color = PaletaMovil.TarjetaOscura): Color =
    MaterialTheme.colorScheme.primary.copy(alpha = intensidad).compositeOver(sobre)

/**
 * Pestaña de la barra inferior. [seccion] es la sección que abre; [aviso] > 0 pinta un globo.
 * [iconoActivo] es el mismo dibujo, relleno.
 */
internal data class ItemNavegacion(
    val etiqueta: String,
    val icono: ImageVector,
    val iconoActivo: ImageVector,
    val seccion: Int,
    val aviso: Int = 0,
    /** Lo que lee TalkBack, si la etiqueta sola no alcanza. */
    val descripcion: String = etiqueta
)

/** Lo que ocupa la barra inferior, que flota: el contenido pasa por detrás y lo deja libre al final. */
internal val LocalAltoBarra = compositionLocalOf { 0.dp }

/** Desplazamiento de una pantalla con barra: al llegar abajo, lo último queda por encima de ella. */
@Composable
internal fun Modifier.desplazable(estado: ScrollState = rememberScrollState()): Modifier =
    verticalScroll(estado).padding(bottom = LocalAltoBarra.current)

private val AIRE_BARRA = 8.dp
/** El círculo del centro con su aro, que es del color del fondo. */
private val DIAMETRO_CENTRAL = 66.dp
private val ARO_CENTRAL = 4.dp
private val ALTO_ICONO = 32.dp
private val AIRE_SOBRE_ICONO = 10.dp

/**
 * Barra inferior flotante: cinco espacios iguales y el del centro en un círculo que sobresale. El círculo
 * va encima de su etiqueta, dentro de su espacio, así que no tapa a nadie. Por debajo queda libre la
 * barra de gestos o los tres botones de Android.
 */
@Composable
internal fun BarraInferior(items: List<ItemNavegacion>, seleccionado: Int, onSeleccionar: (Int) -> Unit) {
    // Lo que pasa por detrás se apaga hacia abajo: sin esto asomaría texto suelto bajo la barra.
    val apagado = Brush.verticalGradient(0f to Color.Transparent, 0.6f to PaletaMovil.Fondo.copy(alpha = 0.92f), 1f to PaletaMovil.Fondo)
    val fondo = PaletaMovil.Fondo
    val botones = WindowInsets.navigationBars.getBottom(LocalDensity.current)
    Box(
        Modifier.fillMaxWidth().background(apagado)
            // Debajo de la placa (el aire y los botones de Android) nada se transparenta.
            .drawBehind {
                val alto = botones + AIRE_BARRA.toPx()
                drawRect(fondo, Offset(0f, size.height - alto), Size(size.width, alto))
            }
            .windowInsetsPadding(WindowInsets.navigationBars)
            .padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = AIRE_BARRA),
        contentAlignment = Alignment.BottomCenter
    ) {
        BoxWithConstraints(Modifier.widthIn(max = 560.dp).fillMaxWidth()) {
            val letra = letraQueCabe(items.map { it.etiqueta }, maxWidth / items.size - 4.dp)
            // La placa empieza donde empiezan las otras cuatro: lo que falta es lo que sobresale el círculo.
            Surface(
                Modifier.matchParentSize().padding(top = DIAMETRO_CENTRAL - ALTO_ICONO - AIRE_SOBRE_ICONO),
                shape = RoundedCornerShape(24.dp),
                color = PaletaMovil.Tarjeta,
                border = BorderStroke(1.dp, PaletaMovil.Borde),
                shadowElevation = 8.dp
            ) {}
            Row(Modifier.fillMaxWidth().selectableGroup(), verticalAlignment = Alignment.Bottom) {
                items.forEachIndexed { i, item ->
                    PestanaBarra(item, seleccionado == item.seccion, central = i == items.size / 2, letra, Modifier.weight(1f)) { onSeleccionar(item.seccion) }
                }
            }
        }
    }
}

/** Con la letra del teléfono en grande, la mayor con la que ninguna etiqueta se corta; la misma para todas. */
@Composable
private fun letraQueCabe(etiquetas: List<String>, ancho: Dp): TextUnit {
    val medidor = rememberTextMeasurer()
    val densidad = LocalDensity.current
    val estilo = LETRA_BARRA.copy(fontFamily = MaterialTheme.typography.bodyMedium.fontFamily)
    return remember(etiquetas, ancho, densidad, estilo) {
        val masAncha = etiquetas.maxOf { medidor.measure(it, estilo, softWrap = false, maxLines = 1, density = densidad).size.width }
        val cabe = with(densidad) { ancho.toPx() }
        if (masAncha <= cabe) estilo.fontSize else with(densidad) { (estilo.fontSize.toPx() * cabe / masAncha).toSp() }
    }
}

private val LETRA_BARRA = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold)

@Composable
private fun PestanaBarra(item: ItemNavegacion, activo: Boolean, central: Boolean, letra: TextUnit, modifier: Modifier, onClick: () -> Unit) {
    val acento = MaterialTheme.colorScheme.primary
    val color = if (activo) acento else PaletaMovil.TextoSecundario
    val interaccion = remember { MutableInteractionSource() }
    Column(
        modifier.then(if (central) Modifier else Modifier.clip(RoundedCornerShape(24.dp)))
            // El del centro responde encogiéndose: la onda se vería como un cuadro detrás del círculo.
            .selectable(activo, interaccion, if (central) null else ripple(), role = Role.Tab, onClick = onClick)
            .semantics { if (item.descripcion != item.etiqueta) contentDescription = item.descripcion }
            .padding(top = if (central) 0.dp else AIRE_SOBRE_ICONO, bottom = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (central) {
            Surface(
                Modifier.escalaAlPresionar(interaccion).requiredSize(DIAMETRO_CENTRAL),
                shape = CircleShape, color = acento, border = BorderStroke(ARO_CENTRAL, PaletaMovil.Fondo), shadowElevation = 6.dp
            ) { Box(contentAlignment = Alignment.Center) { IconoPestana(item, relleno = true, MaterialTheme.colorScheme.onPrimary, 30.dp) } }
        } else {
            Box(Modifier.size(width = 52.dp, height = ALTO_ICONO), contentAlignment = Alignment.Center) {
                IconoPestana(item, relleno = activo, color, 24.dp)
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(item.etiqueta, color = color, fontSize = letra, lineHeight = letra * 1.25f, maxLines = 1, softWrap = false,
            fontWeight = if (activo) FontWeight.Bold else FontWeight.Medium)
    }
}

@Composable
private fun IconoPestana(item: ItemNavegacion, relleno: Boolean, color: Color, tamano: Dp) {
    BadgedBox(badge = { if (item.aviso > 0) Globo(item.aviso) }) {
        Icon(if (relleno) item.iconoActivo else item.icono, contentDescription = null, tint = color, modifier = Modifier.size(tamano))
    }
}

/** La misma en la barra del socio y en la del entrenador. */
internal fun itemsSocio(noLeidos: Int) = listOf(
    ItemNavegacion("Inicio", Icons.Outlined.Home, Icons.Rounded.Home, 0),
    ItemNavegacion("Rutina", Icons.AutoMirrored.Outlined.Assignment, Icons.AutoMirrored.Rounded.Assignment, 1),
    ItemNavegacion("QR", Icons.Rounded.QrCodeScanner, Icons.Rounded.QrCodeScanner, 3, descripcion = "Escanear el QR para entrar"),
    itemMensajes(noLeidos),
    ItemNavegacion("Perfil", Icons.Outlined.Person, Icons.Rounded.Person, 5)
)

internal fun itemsEntrenador(noLeidos: Int) = listOf(
    ItemNavegacion("Inicio", Icons.Outlined.Home, Icons.Rounded.Home, 0),
    ItemNavegacion("Socios", Icons.Outlined.People, Icons.Rounded.People, 1),
    ItemNavegacion("Rutinas", Icons.Rounded.FitnessCenter, Icons.Rounded.FitnessCenter, 3),
    itemMensajes(noLeidos),
    ItemNavegacion("Perfil", Icons.Outlined.Person, Icons.Rounded.Person, 4)
)

/** La pestaña de Mensajes: no es una sección de la pantalla principal. */
internal const val SECCION_MENSAJES = 6

internal fun itemMensajes(noLeidos: Int) = ItemNavegacion(
    "Mensajes", Icons.Outlined.ChatBubbleOutline, Icons.Rounded.ChatBubble, 6, aviso = noLeidos,
    descripcion = if (noLeidos > 0) "Mensajes, $noLeidos sin leer" else "Mensajes"
)

/** El número de pendientes. Crece con la letra del teléfono hasta donde cabe en la barra. */
@Composable
private fun Globo(cuantos: Int, modifier: Modifier = Modifier) = Badge {
    val letra = with(LocalDensity.current) { (11 * fontScale.coerceAtMost(1.25f)).dp.toSp() }
    Text(if (cuantos > 99) "99+" else cuantos.toString(), modifier, fontSize = letra, lineHeight = letra * 1.2f)
}

/** La campana del inicio: abre los avisos y dice cuántos faltan por leer. */
@Composable
internal fun CampanaAvisos(noLeidos: Int, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(48.dp).semantics { contentDescription = if (noLeidos > 0) "Avisos, $noLeidos sin leer" else "Avisos" }
    ) {
        BadgedBox(badge = { if (noLeidos > 0) Globo(noLeidos, Modifier.clearAndSetSemantics { }) }) {
            Icon(
                if (noLeidos > 0) Icons.Rounded.Notifications else Icons.Outlined.Notifications,
                contentDescription = null, tint = PaletaMovil.Texto, modifier = Modifier.size(26.dp)
            )
        }
    }
}

/** Título de pantalla con la tipografía de titulares y una línea de contexto. */
@Composable
internal fun SeccionHeader(titulo: String, subtitulo: String) {
    Text(titulo, color = PaletaMovil.Texto, fontSize = 30.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
    Text(subtitulo, color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
}

@Composable
internal fun BotonVolver(onVolver: () -> Unit) {
    TextButton(onClick = onVolver, contentPadding = PaddingValues(0.dp), modifier = Modifier.heightIn(min = 48.dp)) {
        // Texto claro: con un acento oscuro del gimnasio, «Volver» no se veía.
        Text("← Volver", color = PaletaMovil.TextoSuave, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}

/** Estado en una píldora: verde si está activo, el acento si no. */
@Composable
internal fun EstadoBadge(texto: String) {
    // "Inactivo" también contiene "activ": se compara el estado exacto.
    val esActivo = texto.equals("Activo", ignoreCase = true) || texto.lowercase().contains("access")
    Surface(shape = RoundedCornerShape(16.dp), color = if (esActivo) PaletaMovil.VerdeFondo else tinteAcento()) {
        Text(
            texto,
            color = if (esActivo) PaletaMovil.Verde else MaterialTheme.colorScheme.primary,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

/** Fila de cifras (ejercicios, peso, socios, rutinas…) separadas por líneas finas. */
@Composable
internal fun ResumenMetricas(metricas: List<Pair<String, String>>) {
    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = PaletaMovil.TarjetaOscura) {
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp, horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            metricas.forEachIndexed { i, (etiqueta, valor) ->
                if (i > 0) Box(Modifier.width(1.dp).height(34.dp).background(PaletaMovil.Borde))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(valor, color = PaletaMovil.Texto, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(etiqueta, color = PaletaMovil.TextoSecundario, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Acceso directo en tarjeta: ícono, título y chevron. */
@Composable
internal fun AccionRapida(titulo: String, icono: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit, bloqueada: Boolean = false) {
    val interaccion = remember { MutableInteractionSource() }
    Row(
        modifier.heightIn(min = 58.dp).escalaAlPresionar(interaccion).clip(RoundedCornerShape(16.dp))
            .background(PaletaMovil.Tarjeta)
            .clickable(interactionSource = interaccion, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icono, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
        Text(titulo, color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 10.dp))
        if (bloqueada) Icon(Icons.Rounded.Lock, "No incluida en tu plan", tint = PaletaMovil.TextoSecundario, modifier = Modifier.size(16.dp))
        else Icon(Icons.Rounded.ChevronRight, null, tint = PaletaMovil.TextoSecundario, modifier = Modifier.size(16.dp))
    }
}

/**
 * Fila de lista con ícono (o foto) en círculo, título, detalle y un extremo derecho opcional.
 * La usan las listas de socios y de rutinas.
 */
@Composable
internal fun FilaTarjeta(
    titulo: String,
    detalle: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    inicio: @Composable BoxScope.() -> Unit,
    fin: @Composable (() -> Unit)? = null
) {
    val interaccion = remember { MutableInteractionSource() }
    Row(
        modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp))
            .background(PaletaMovil.TarjetaOscura)
            .then(if (onClick != null) Modifier.escalaAlPresionar(interaccion)
                .clickable(interactionSource = interaccion, indication = null, role = Role.Button, onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(42.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center, content = inicio)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(titulo, color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detalle, color = PaletaMovil.TextoSecundario, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (fin != null) {
            Spacer(Modifier.width(8.dp))
            fin()
        } else if (onClick != null) {
            Icon(Icons.Rounded.ChevronRight, null, tint = PaletaMovil.TextoSecundario, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
internal fun EstadoVacio(titulo: String, detalle: String) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(PaletaMovil.Campo).padding(20.dp)) {
        Column {
            Text(titulo, color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Black)
            Spacer(Modifier.height(4.dp))
            Text(detalle, color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
        }
    }
}

@Composable
internal fun PantallaCargando(texto: String) {
    Box(Modifier.fillMaxWidth().padding(64.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
            Spacer(Modifier.height(16.dp))
            Text(texto, color = PaletaMovil.TextoSecundario, fontSize = 14.sp, textAlign = TextAlign.Center)
        }
    }
}

/** Aviso discreto cuando alguna sección no cargó; el resto de la app sigue usable. */
@Composable
internal fun AvisoCargaParcial(secciones: List<String>, motivo: String, onReintentar: () -> Unit) {
    val lista = when (secciones.size) {
        1 -> secciones[0]
        else -> secciones.dropLast(1).joinToString(", ") + " y " + secciones.last()
    }
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
        shape = RoundedCornerShape(14.dp),
        color = PaletaMovil.ErrorFondo,
        border = BorderStroke(1.dp, PaletaMovil.ErrorBorde)
    ) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("No se pudo actualizar: $lista", color = PaletaMovil.Texto, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(motivo, color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
            }
            TextButton(onClick = onReintentar, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Reintentar", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Barra que avanza o baja con suavidad. [descripcion] es lo que lee TalkBack en vez del porcentaje. */
@Composable
internal fun BarraAvance(fraccion: Float, color: Color, modifier: Modifier = Modifier, descripcion: String? = null, alEntrar: Boolean = true) {
    val meta = fraccion.coerceIn(0f, 1f)
    val reducir = movimientoReducido()
    // Al entrar en la pantalla se llena desde cero.
    var mostrada by remember { mutableFloatStateOf(if (alEntrar && !reducir) 0f else meta) }
    LaunchedEffect(meta) { mostrada = meta }
    val animada by animateFloatAsState(mostrada, tween(if (reducir) 0 else 600), label = "avance")
    Box(
        modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(PaletaMovil.Borde)
            .clearAndSetSemantics {
                progressBarRangeInfo = ProgressBarRangeInfo(meta, 0f..1f)
                if (descripcion != null) contentDescription = descripcion
            }
    ) {
        Box(Modifier.fillMaxWidth(animada).fillMaxHeight().background(color, CircleShape))
    }
}

/** La unidad que eligió quien tiene la sesión; kilos si no eligió. */
@Composable
internal fun unidadDelSocio(): Unidad {
    val context = LocalContext.current
    val cuenta = remember { SessionStore.ultimaCuenta(context) }
    val flujo = remember(cuenta) { cuenta?.let { DatosLocales.de(context).registro.observarUnidad(it) } ?: flowOf(Unidad.KG) }
    return flujo.collectAsState(Unidad.KG).value
}

/** «40 kg» o «88.2 lb» a partir de los kilos de la API; «—» sin dato. */
internal fun pesoEn(kg: Double?, unidad: Unidad): String = "${numeroCorto(kg?.let { enUnidad(it, unidad) })} ${unidad.simbolo}"

/** Kilos o libras, a la vista: la elección vale en toda la app (a la API siempre van kilos). */
@Composable
internal fun SelectorUnidad(unidad: Unidad, onElegir: (Unidad) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.clip(RoundedCornerShape(12.dp)).background(PaletaMovil.Campo).padding(3.dp).selectableGroup()) {
        Unidad.entries.forEach { opcion ->
            val activa = opcion == unidad
            Box(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .background(if (activa) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .selectable(activa, role = Role.RadioButton) { onElegir(opcion) }
                    .semantics { contentDescription = opcion.hablada.replaceFirstChar { it.uppercase() } }
                    .heightIn(min = 42.dp).widthIn(min = 56.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    opcion.simbolo, fontSize = 15.sp, fontWeight = FontWeight.Bold,
                    color = if (activa) MaterialTheme.colorScheme.onPrimary else PaletaMovil.TextoSecundario,
                    modifier = Modifier.clearAndSetSemantics {}
                )
            }
        }
    }
}
