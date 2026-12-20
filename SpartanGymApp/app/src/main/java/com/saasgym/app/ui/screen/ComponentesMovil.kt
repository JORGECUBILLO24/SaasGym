package com.saasgym.app.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.ui.components.escalaAlPresionar
import com.saasgym.app.ui.theme.FuenteTitulo

/**
 * Sistema visual de la app móvil, compartido por la pantalla del socio y la del entrenador.
 * Antes cada una tenía su propia paleta y sus propias piezas (barra inferior, encabezados,
 * errores), y se notaba que eran dos apps distintas.
 */
internal object PaletaMovil {
    val Fondo = Color(0xFF0A0A0A)
    /** Tarjetas y bloques principales. */
    val Tarjeta = Color(0xFF1B1B20)
    /** Filas de listas sobre el fondo. */
    val TarjetaOscura = Color(0xFF111111)
    val Campo = Color(0xFF181818)
    val Borde = Color(0xFF242424)
    val TextoSecundario = Color(0xFF8A8A8A)
    val TextoSuave = Color(0xFFD0D0D6)
    /** Texto apagado pero legible (días que aún no llegan): 3.3:1 sobre la tarjeta. */
    val TextoFuturo = Color(0xFF6E6E76)
    val Verde = Color(0xFF22C55E)
    val Ambar = Color(0xFFF5A524)
    val Error = Color(0xFFFF8A8A)
}

/**
 * Fondo teñido con el acento que se elige en la web (chips, avisos de marca). Sustituye a los
 * rojos oscuros fijos: con otra paleta quedaban rojos aunque el gimnasio fuera azul o verde.
 */
@Composable
internal fun tinteAcento(intensidad: Float = 0.12f, sobre: Color = PaletaMovil.TarjetaOscura): Color =
    MaterialTheme.colorScheme.primary.copy(alpha = intensidad).compositeOver(sobre)

/** Pestaña de la barra inferior. [aviso] > 0 pinta un globo con el número. */
internal data class ItemNavegacion(val etiqueta: String, val icono: ImageVector, val aviso: Int = 0)

/** Barra inferior flotante (cápsula). El margen del sistema va fuera para no dejar huecos. */
@Composable
internal fun BarraInferior(items: List<ItemNavegacion>, seleccionado: Int, onSeleccionar: (Int) -> Unit) {
    Surface(
        modifier = Modifier.navigationBarsPadding().padding(horizontal = 12.dp, vertical = 6.dp),
        shape = RoundedCornerShape(16.dp),
        color = PaletaMovil.Tarjeta.copy(alpha = 0.95f),
        tonalElevation = 0.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.07f))
    ) {
        NavigationBar(containerColor = Color.Transparent, tonalElevation = 0.dp, windowInsets = WindowInsets(0, 0, 0, 0)) {
            items.forEachIndexed { i, item ->
                val activo = seleccionado == i
                NavigationBarItem(
                    selected = activo,
                    onClick = { onSeleccionar(i) },
                    icon = {
                        BadgedBox(badge = {
                            if (item.aviso > 0) Badge { Text(if (item.aviso > 99) "99+" else item.aviso.toString()) }
                        }) {
                            Icon(item.icono, contentDescription = item.etiqueta, modifier = Modifier.size(24.dp))
                        }
                    },
                    label = {
                        Text(item.etiqueta, fontSize = 12.sp, maxLines = 1,
                            fontWeight = if (activo) FontWeight.SemiBold else FontWeight.Medium)
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Color.White,
                        // Blanco y no el acento: el acento de algunos gimnasios es tan oscuro que no se leía.
                        selectedTextColor = Color.White,
                        unselectedIconColor = PaletaMovil.TextoSecundario,
                        unselectedTextColor = PaletaMovil.TextoSecundario,
                        indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
                    )
                )
            }
        }
    }
}

/** Título de pantalla con la tipografía de titulares y una línea de contexto. */
@Composable
internal fun SeccionHeader(titulo: String, subtitulo: String) {
    Text(titulo, color = Color.White, fontSize = 30.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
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
    Surface(shape = RoundedCornerShape(16.dp), color = if (esActivo) Color(0xFF0D2B18) else tinteAcento()) {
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
                    Text(valor, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(etiqueta, color = PaletaMovil.TextoSecundario, fontSize = 12.sp, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Acceso directo en tarjeta: ícono, título y chevron. */
@Composable
internal fun AccionRapida(titulo: String, icono: ImageVector, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val interaccion = remember { MutableInteractionSource() }
    Row(
        modifier.heightIn(min = 58.dp).escalaAlPresionar(interaccion).clip(RoundedCornerShape(16.dp))
            .background(PaletaMovil.Tarjeta)
            .clickable(interactionSource = interaccion, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icono, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
        Text(titulo, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 10.dp))
        Icon(Icons.Rounded.ChevronRight, null, tint = PaletaMovil.TextoSecundario, modifier = Modifier.size(16.dp))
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
            Text(titulo, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            Text(titulo, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Black)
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
        color = Color(0xFF241719),
        border = BorderStroke(1.dp, Color(0xFF6B252B))
    ) {
        Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("No se pudo actualizar: $lista", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(motivo, color = Color(0xFFB7A7A8), fontSize = 12.sp)
            }
            TextButton(onClick = onReintentar, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Reintentar", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}
