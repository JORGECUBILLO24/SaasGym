package com.saasgym.app.ui.screen

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.entrenamiento.Propuesta
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.entrenamiento.bajarPeso
import com.saasgym.app.entrenamiento.bajarRepeticiones
import com.saasgym.app.entrenamiento.leerPeso
import com.saasgym.app.entrenamiento.leerRepeticiones
import com.saasgym.app.entrenamiento.pesoConUnidad
import com.saasgym.app.entrenamiento.pesoEscrito
import com.saasgym.app.entrenamiento.pesoHablado
import com.saasgym.app.entrenamiento.subirPeso
import com.saasgym.app.entrenamiento.subirRepeticiones
import com.saasgym.app.entrenamiento.textoPeso
import com.saasgym.app.ui.theme.FuenteTitulo
import kotlinx.coroutines.delay

/**
 * Peso y repeticiones, con − y + a los lados y el número en el medio. [de] completa lo que lee
 * TalkBack cuando no es la serie de ahora (« de la serie 1»).
 */
@Composable
internal fun ControlesSerie(propuesta: Propuesta, unidad: Unidad, etiquetaPeso: String, de: String = "", alCambiar: (Propuesta) -> Unit) {
    val (peso, repeticiones) = propuesta
    var escribiendo by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Ajuste(
            etiqueta = etiquetaPeso, que = "peso$de",
            valor = peso?.let { pesoConUnidad(it, unidad) } ?: "—", hablado = pesoHablado(peso, unidad),
            alBajar = { alCambiar(propuesta.copy(pesoCentesimas = bajarPeso(peso, unidad))) },
            alSubir = { alCambiar(propuesta.copy(pesoCentesimas = subirPeso(peso, unidad))) },
            alTocar = { escribiendo = "peso" }
        )
        Ajuste(
            etiqueta = "Repeticiones", que = "repeticiones$de",
            valor = repeticiones?.toString() ?: "—", hablado = repeticiones?.toString() ?: "sin definir",
            alBajar = { alCambiar(propuesta.copy(repeticiones = bajarRepeticiones(repeticiones))) },
            alSubir = { alCambiar(propuesta.copy(repeticiones = subirRepeticiones(repeticiones))) },
            alTocar = { escribiendo = "repeticiones" }
        )
    }

    when (escribiendo) {
        "peso" -> EscribirNumero(
            titulo = "$etiquetaPeso (${unidad.simbolo})", inicial = peso?.let { textoPeso(it, unidad) }.orEmpty(), teclado = KeyboardType.Decimal,
            sirve = { leerPeso(it, unidad) != null }, onCancelar = { escribiendo = null }
        ) { texto -> escribiendo = null; alCambiar(propuesta.copy(pesoCentesimas = pesoEscrito(texto, unidad, peso))) }
        "repeticiones" -> EscribirNumero(
            titulo = "Repeticiones", inicial = repeticiones?.toString().orEmpty(), teclado = KeyboardType.Number,
            sirve = { leerRepeticiones(it) != null }, onCancelar = { escribiendo = null }
        ) { texto -> escribiendo = null; alCambiar(propuesta.copy(repeticiones = leerRepeticiones(texto))) }
    }
}

@Composable
private fun Ajuste(
    etiqueta: String, que: String, valor: String, hablado: String, alBajar: () -> Unit, alSubir: () -> Unit, alTocar: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BotonAjuste(Icons.Rounded.Remove, "Bajar $que, $hablado", alBajar)
        Column(
            Modifier.weight(1f).heightIn(min = 64.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = alTocar)
                .clearAndSetSemantics {
                    // Se anuncia al cambiar: con TalkBack se oye el valor nuevo después de cada toque.
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = "$etiqueta, $hablado. Tocar para escribirlo"
                    role = Role.Button
                    onClick { alTocar(); true }
                },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            val reducir = movimientoReducido()
            AnimatedContent(
                valor, label = "valor",
                transitionSpec = {
                    if (reducir) EnterTransition.None togetherWith ExitTransition.None
                    else (slideInVertically(tween(150)) { it / 2 } + fadeIn(tween(150))) togetherWith (slideOutVertically(tween(150)) { -it / 2 } + fadeOut(tween(90)))
                }
            ) {
                Text(it, color = PaletaMovil.Texto, fontSize = 34.sp, lineHeight = 36.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            }
            Text(etiqueta, color = PaletaMovil.TextoSecundario, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
        BotonAjuste(Icons.Rounded.Add, "Subir $que, $hablado", alSubir)
    }
}

/** Un toque da un paso; mantenerlo repite, cada vez más rápido. */
@Composable
private fun BotonAjuste(icono: ImageVector, descripcion: String, alPaso: () -> Unit) {
    val paso by rememberUpdatedState(alPaso)
    val interaccion = remember { MutableInteractionSource() }
    val presionado by interaccion.collectIsPressedAsState()
    var repitio by remember { mutableStateOf(false) }
    LaunchedEffect(presionado) {
        repitio = false
        if (!presionado) return@LaunchedEffect
        delay(450)
        var espera = 200L
        while (true) {
            repitio = true
            paso()
            delay(espera)
            espera = (espera * 85 / 100).coerceAtLeast(60)
        }
    }
    Surface(
        // Al soltar después de repetir llega también el toque: ese no cuenta.
        onClick = { if (repitio) repitio = false else paso() },
        modifier = Modifier.size(64.dp).semantics { contentDescription = descripcion; role = Role.Button },
        shape = RoundedCornerShape(16.dp), color = PaletaMovil.Campo, interactionSource = interaccion
    ) {
        Box(contentAlignment = Alignment.Center) { Icon(icono, contentDescription = null, tint = PaletaMovil.Texto, modifier = Modifier.size(30.dp)) }
    }
}

@Composable
private fun EscribirNumero(
    titulo: String, inicial: String, teclado: KeyboardType, sirve: (String) -> Boolean, onCancelar: () -> Unit, onListo: (String) -> Unit
) {
    var texto by remember { mutableStateOf(TextFieldValue(inicial, TextRange(0, inicial.length))) }
    val foco = remember { FocusRequester() }
    val valido = sirve(texto.text)
    AlertDialog(
        onDismissRequest = onCancelar,
        title = { Text(titulo, color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = texto, onValueChange = { texto = it }, singleLine = true, isError = texto.text.isNotEmpty() && !valido,
                supportingText = if (texto.text.isEmpty() || valido) null else { { Text("Ese número no sirve. Revísalo.") } },
                keyboardOptions = KeyboardOptions(keyboardType = teclado, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (valido) onListo(texto.text) }),
                modifier = Modifier.fillMaxWidth().focusRequester(foco)
            )
            LaunchedEffect(Unit) { foco.requestFocus() }
        },
        confirmButton = {
            TextButton(onClick = { onListo(texto.text) }, enabled = valido) {
                Text("Listo", fontWeight = FontWeight.Bold, color = if (valido) MaterialTheme.colorScheme.primary else PaletaMovil.TextoSecundario)
            }
        },
        dismissButton = { TextButton(onClick = onCancelar) { Text("Cancelar", color = PaletaMovil.TextoSecundario) } },
        containerColor = PaletaMovil.Tarjeta
    )
}
