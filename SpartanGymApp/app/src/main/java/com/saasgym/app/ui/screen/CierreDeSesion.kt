package com.saasgym.app.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.saasgym.app.network.EsperaServidor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Pregunta antes de cerrar sesión. Si falta algo por subir ofrece subirlo primero: [subirTodo] dice
 * cuántos quedan. Si algo no sube no se cierra; el socio decide.
 */
@Composable
internal fun DialogoCerrarSesion(
    series: Int, checks: Int, subirTodo: suspend () -> Int, haySesion: () -> Boolean, onCerrar: () -> Unit, onCancelar: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var subiendo by remember { mutableStateOf(false) }
    // Lo que faltaba al empezar: mientras sube, los números bajan y el diálogo no debe cambiar solo.
    var habia by remember { mutableStateOf(false) }
    var quedan by remember { mutableStateOf<Int?>(null) }
    var tarda by remember { mutableStateOf(false) }
    val conPendientes = habia || series + checks > 0

    fun subir() {
        habia = true
        subiendo = true
        scope.launch {
            val faltan = try {
                subirTodo()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                series + checks // p. ej. el celular sin espacio
            } finally {
                subiendo = false
            }
            // Si la sesión venció, ya no se puede subir más: se cierra y lo que falta queda oculto.
            if (faltan == 0 || !haySesion()) onCerrar() else quedan = faltan
        }
    }

    LaunchedEffect(subiendo) {
        tarda = false
        if (subiendo) { delay(EsperaServidor.AVISO_DESPUES_DE_SEGUNDOS * 1000); tarda = true }
    }

    AlertDialog(
        onDismissRequest = onCancelar,
        icon = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("¿Cerrar sesión?", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (subiendo) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                        Text("Subiendo…", color = PaletaMovil.Texto)
                    }
                    if (tarda) Text(EsperaServidor.MENSAJE_ACTIVANDO, color = PaletaMovil.TextoSecundario)
                } else {
                    Text("Tendrás que volver a ingresar tu correo y contraseña (o tu huella) para entrar.", color = PaletaMovil.TextoSecundario)
                    val faltan = quedan
                    val aviso = if (faltan == null) textoCierreConPendientes(series, checks)
                    else "No se pudo subir todo: faltan $faltan. ${motivoFallo(null)} Si cierras igual, quedan ocultos en este celular " +
                        "y se suben cuando vuelvas a entrar con tu cuenta."
                    aviso?.let { Text(it, color = PaletaMovil.Texto) }
                }
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val ancho = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                if (!conPendientes) {
                    Button(onClick = onCerrar, modifier = ancho, shape = RoundedCornerShape(12.dp)) { Text("Cerrar sesión", fontWeight = FontWeight.Bold) }
                } else {
                    Button(onClick = ::subir, enabled = !subiendo, modifier = ancho, shape = RoundedCornerShape(12.dp)) {
                        Text(if (quedan == null) "Subir y cerrar" else "Intentar de nuevo", fontWeight = FontWeight.Bold)
                    }
                    TextButton(onClick = onCerrar, enabled = !subiendo, modifier = ancho) { Text("Cerrar igual", color = PaletaMovil.TextoSuave) }
                }
                TextButton(onClick = onCancelar, modifier = ancho) { Text("Cancelar", color = PaletaMovil.TextoSecundario) }
            }
        },
        containerColor = PaletaMovil.Campo,
        shape = RoundedCornerShape(16.dp)
    )
}
