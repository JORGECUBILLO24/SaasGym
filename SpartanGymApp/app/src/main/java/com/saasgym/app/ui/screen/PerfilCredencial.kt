package com.saasgym.app.ui.screen

import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.material3.MaterialTheme
import android.graphics.BitmapFactory
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.ui.components.escalaAlPresionar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL

/**
 * Credencial del perfil (socio y entrenador): portada con foto y nombre, dos datos destacados
 * y la lista de información de la cuenta.
 */
@Composable
internal fun CredencialSistemaCard(
    nombre: String,
    correo: String,
    bloqueTitulo: String,
    bloqueValor: String,
    sucursal: String,
    permisos: String,
    detalles: List<Pair<String, String>> = emptyList(),
    onCambiarFoto: (() -> Unit)? = null,
    subiendoFoto: Boolean = false,
    fotoUrl: String? = null,
    appConfig: AppConfigResponse = AppConfigResponse(),
    modifier: Modifier = Modifier.fillMaxWidth(),
    /** Botones al pie (editar, cerrar sesión): van dentro para que todo quepa en una pantalla. */
    acciones: (@Composable () -> Unit)? = null,
    /**
     * Alto visible de la pantalla: la credencial lo ocupa entero y los botones bajan hasta el pie,
     * sin espacio vacío debajo. Si el teléfono es más pequeño, el contenido manda y se desplaza.
     */
    altoMinimo: androidx.compose.ui.unit.Dp = 0.dp,
    /** Segunda tarjeta destacada (p. ej. «Socios a cargo»); sin ella, el vencimiento o la sucursal. */
    bloque2: Pair<String, String>? = null
) {
    // El acento del tema: la paleta de la web ajustada para leerse en el modo del teléfono.
    val acento = com.saasgym.app.ui.theme.LocalSaasGymAccent.current
    val press = remember { MutableInteractionSource() }
    val filas = detalles.distinctBy { it.first.lowercase() }
    val vencimiento = filas.firstOrNull { it.first.equals("Vencimiento", true) }?.second
    // El perfil ocupa el alto visible sin desplazarse: lo que sobra se reparte por igual entre la
    // portada, las tarjetas, la lista y los botones (estos quedan al pie). Cada bloque guarda al
    // menos 12 dp de separación cuando no sobra espacio.
    // La portada va de borde a borde y sube por detrás de la barra de estado, fundida con el fondo
    // como el login; el resto lleva sus márgenes laterales.
    val barraEstado = androidx.compose.foundation.layout.WindowInsets.statusBars
        .asPaddingValues().calculateTopPadding()
    Column(
        modifier.fillMaxWidth().heightIn(min = altoMinimo).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        PortadaMovil(appConfig.fondoLogin, Modifier.fillMaxWidth().height(228.dp + barraEstado), bordeABorde = true) {
            Column(
                // Abajo, el tramo en que la foto se funde con el fondo queda libre de texto.
                Modifier.fillMaxSize().padding(top = barraEstado).padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 38.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Mi perfil", color = PaletaMovil.Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Surface(shape = RoundedCornerShape(50), color = Color.Black.copy(alpha = 0.56f)) {
                        Text(permisos.ifBlank { "Cuenta" }, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp), maxLines = 1)
                    }
                }
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(84.dp).escalaAlPresionar(press)
                            .then(
                                if (onCambiarFoto != null) Modifier.clickable(
                                    enabled = !subiendoFoto, interactionSource = press, indication = null,
                                    role = Role.Button, onClickLabel = "Cambiar foto de perfil", onClick = onCambiarFoto
                                ) else Modifier
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(Modifier.size(78.dp), shape = CircleShape, color = Color(0xFF303038), border = BorderStroke(2.5.dp, PaletaMovil.Texto.copy(alpha = 0.88f))) {
                            FotoPerfilCredencial(fotoUrl, Modifier.fillMaxSize()) {
                                Text(iniciales(nombre), color = PaletaMovil.Texto, fontSize = 23.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        if (onCambiarFoto != null) Surface(Modifier.align(Alignment.BottomEnd).size(28.dp), shape = CircleShape, color = acento, border = BorderStroke(2.dp, Color(0xFF0A0A0C))) {
                            Box(contentAlignment = Alignment.Center) {
                                if (subiendoFoto) CircularProgressIndicator(Modifier.size(15.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                                else Icon(Icons.Outlined.CameraAlt, "Cambiar foto", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                    Column(Modifier.weight(1f).padding(bottom = 4.dp)) {
                        Text(nombre.ifBlank { "Mi perfil" }, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(correo.ifBlank { "Sin correo registrado" }, color = Color(0xFFE0E0E4), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Row(Modifier.padding(top = 4.dp).padding(horizontal = 20.dp).height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CredencialDatoPrincipal(bloqueTitulo, bloqueValor.ifBlank { "Sin asignar" }, Modifier.weight(1f).fillMaxHeight())
            // Vacío: no hay plan. «—»: no se pudo saber.
            val (titulo2, valor2) = bloque2 ?: when {
                vencimiento == null -> "Sucursal" to sucursal.ifBlank { "Sin asignar" }
                vencimiento.isBlank() -> "Para renovar" to "Pagos o recepción"
                vencimiento == CARGANDO -> "Vence" to CARGANDO
                else -> "Vence" to (fechaMovil(vencimiento).takeIf { it != "Sin fecha" } ?: "—")
            }
            CredencialDatoPrincipal(titulo2, valor2, Modifier.weight(1f).fillMaxHeight())
        }
        // La lista de datos como antes, sin el título «Tu información» y con filas un poco más
        // bajas: así el perfil se ve completo, sin desplazarse.
        Surface(shape = RoundedCornerShape(16.dp), color = PaletaMovil.Tarjeta, modifier = Modifier.fillMaxWidth().padding(top = 12.dp).padding(horizontal = 20.dp)) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                // Si la tarjeta de arriba ya muestra la sucursal (no hay vencimiento), no se repite aquí.
                val otrasFilas = (if (vencimiento != null || bloque2 != null) listOf("Sucursal" to sucursal) else emptyList()) + filas.filterNot {
                    it.first.equals("Vencimiento", true) || it.first.equals("Sucursal", true) || it.first.equals("Estado", true)
                }
                otrasFilas.forEachIndexed { i, (titulo, valor) ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(titulo, color = PaletaMovil.TextoSecundario, fontSize = 13.sp, modifier = Modifier.weight(0.42f))
                        Text(valor.ifBlank { "Sin asignar" }, color = PaletaMovil.Texto, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.End, modifier = Modifier.weight(0.58f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (i < otrasFilas.lastIndex) HorizontalDivider(color = PaletaMovil.Texto.copy(alpha = 0.07f))
                }
            }
        }
        acciones?.let { Column(Modifier.padding(top = 12.dp).padding(horizontal = 20.dp)) { it() } }
    }
}

/** Pie del perfil, como antes: la acción a todo el ancho y «Cerrar sesión» debajo, en rojo suave para que se lea. */
@Composable
internal fun AccionesPerfil(textoEditar: String, onEditar: () -> Unit, onCerrarSesion: () -> Unit) {
    Column {
        OutlinedButton(
            onClick = onEditar,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, PaletaMovil.Texto.copy(alpha = 0.16f))
        ) {
            Text(textoEditar, color = PaletaMovil.Texto, fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = onCerrarSesion, modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp)) {
            Icon(Icons.AutoMirrored.Rounded.Logout, null, tint = PaletaMovil.Error, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Cerrar sesión", color = PaletaMovil.Error, fontWeight = FontWeight.Bold)
        }
    }
}

internal fun iniciales(nombre: String): String =
    nombre.trim().split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.take(1) }.uppercase().ifBlank { "?" }

@Composable
private fun CredencialDatoPrincipal(
    titulo: String,
    valor: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.heightIn(min = 76.dp).testTag("dato-principal"),
        shape = RoundedCornerShape(16.dp),
        color = PaletaMovil.Tarjeta,
        border = BorderStroke(1.dp, PaletaMovil.Texto.copy(alpha = 0.08f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = titulo.uppercase(),
                color = PaletaMovil.TextoSecundario,
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.6.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = valor,
                color = PaletaMovil.Texto,
                fontSize = 16.sp,
                fontWeight = FontWeight.Black,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun FotoPerfilCredencial(
    fotoUrl: String?,
    modifier: Modifier = Modifier,
    respaldo: @Composable () -> Unit
) {
    val fuente = fotoUrl?.trim()?.takeIf { it.isNotBlank() }
    var imageBitmap by remember(fuente) {
        mutableStateOf(fuente?.let { cacheImagenes.get(it) }?.asImageBitmap())
    }

    LaunchedEffect(fuente) {
        if (fuente != null && imageBitmap == null) {
            imageBitmap = withContext(Dispatchers.IO) { cargarImagenConfiguracion(fuente)?.asImageBitmap() }
        }
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val imagen = imageBitmap
        if (imagen != null) {
            Image(
                bitmap = imagen,
                contentDescription = "Foto de perfil",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            respaldo()
        }
    }
}

/**
 * Imágenes ya decodificadas (logos, portadas, fotos). Las fotos llegan como data URL de cientos
 * de KB: sin caché se descargaban y decodificaban otra vez cada vez que se mostraba la pantalla.
 */
private val cacheImagenes = object : LruCache<String, android.graphics.Bitmap>(24 * 1024 * 1024) {
    override fun sizeOf(key: String, value: android.graphics.Bitmap): Int = value.byteCount
}

private const val MAXIMO_IMAGEN_BYTES = 8 * 1024 * 1024

/** Descarga con tiempo límite y tope de tamaño: una URL lenta o enorme no cuelga ni llena la memoria. */
private fun descargarImagen(url: String): ByteArray? {
    val conexion = URL(url).openConnection().apply { connectTimeout = 8_000; readTimeout = 15_000 }
    return conexion.getInputStream().use { entrada ->
        val salida = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val leidos = entrada.read(buffer)
            if (leidos < 0) break
            salida.write(buffer, 0, leidos)
            if (salida.size() > MAXIMO_IMAGEN_BYTES) return null
        }
        salida.toByteArray()
    }
}

internal fun cargarImagenConfiguracion(source: String?): android.graphics.Bitmap? {
    val value = source?.trim()?.takeIf { it.isNotBlank() } ?: return null
    cacheImagenes.get(value)?.let { return it }
    return try {
        val bytes = when {
            value.startsWith("data:", ignoreCase = true) -> {
                val base64 = value.substringAfter(",", missingDelimiterValue = "")
                if (base64.isBlank()) null else Base64.decode(base64, Base64.DEFAULT)
            }

            value.startsWith("http://", ignoreCase = true) ||
                value.startsWith("https://", ignoreCase = true) -> descargarImagen(value)

            // Ruta de la API ("/imagenes/fondo_login.webp").
            value.startsWith("/") -> urlArchivoApi(value)?.let(::descargarImagen)

            value.length > 80 && !value.contains("/") -> Base64.decode(value, Base64.DEFAULT)
            else -> null
        } ?: return null

        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.also { cacheImagenes.put(value, it) }
    } catch (_: Exception) {
        null
    }
}


internal fun sucursalPrincipalTexto(appConfig: AppConfigResponse): String {
    val nombre = appConfig.nombreVisibleApp()
    return when {
        nombre.isBlank() -> "Sede principal"
        nombre.contains(",") -> nombre
        else -> "$nombre, Sede principal"
    }
}

internal fun detalleCredencial(titulo: String, valor: String?): Pair<String, String>? {
    val limpio = valor?.trim().orEmpty()
    if (limpio.isBlank()) return null
    val normalizado = limpio.lowercase()
    if (normalizado.startsWith("sin ") || normalizado == "null") return null
    return titulo to limpio
}

internal fun rolLegible(rol: String?): String {
    val limpio = rol?.trim().orEmpty()
        .removePrefix("ROLE_")
        .replace("_", " ")
        .lowercase()
    return limpio.split(" ")
        .filter { it.isNotBlank() }
        .joinToString(" ") { palabra ->
            palabra.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
        }
        .ifBlank { "Sin asignar" }
}
