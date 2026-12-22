package com.saasgym.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.saasgym.app.network.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@Composable
fun MensajeriaScreen(
    esEntrenador: Boolean,
    onVolver: () -> Unit,
    onLeidos: (Int) -> Unit = {}
) {
    var conversaciones by remember { mutableStateOf<List<ConversacionResponse>>(emptyList()) }
    var seleccionada by remember { mutableStateOf<ConversacionResponse?>(null) }
    var mensajes by remember { mutableStateOf<List<MensajeConversacionResponse>>(emptyList()) }
    var texto by remember { mutableStateOf("") }
    var cargando by remember { mutableStateOf(true) }
    var mensajeEstado by remember { mutableStateOf<String?>(null) }
    var reintento by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun cargarLista() {
        try {
            cargando = true
            if (esEntrenador) {
                val response = RetrofitClient.apiService.listarConversaciones()
                if (response.isSuccessful) conversaciones = response.body().orEmpty()
                else if (response.code() == 400) mensajeEstado = "Datos inválidos"
                else mensajeEstado = if (response.code() in 500..599) "Conectando…" else "No se pudo cargar"
            } else {
                val abierta = RetrofitClient.apiService.abrirConversacion()
                if (abierta.isSuccessful && abierta.body() != null) {
                    conversaciones = listOf(abierta.body()!!)
                    mensajeEstado = null
                } else if (abierta.code() in 500..599) {
                    mensajeEstado = "Conectando…"
                } else {
                    mensajeEstado = abierta.errorBody()?.string()?.takeIf { it.isNotBlank() } ?: "No se pudo abrir la conversación"
                }
            }
        } catch (_: Exception) {
            mensajeEstado = "Conectando…"
        } finally {
            cargando = false
        }
    }

    LaunchedEffect(esEntrenador, reintento) { cargarLista() }

    LaunchedEffect(seleccionada?.id) {
        val conversacion = seleccionada ?: return@LaunchedEffect
        suspend fun refrescar() {
            try {
                val despues = mensajes.lastOrNull()?.enviadoEn
                val response = RetrofitClient.apiService.listarMensajes(conversacion.id, despues)
                if (response.isSuccessful) {
                    val nuevos = response.body().orEmpty()
                    mensajes = if (despues == null) nuevos else (mensajes + nuevos).distinctBy { it.id }
                    mensajeEstado = null
                    RetrofitClient.apiService.marcarMensajesLeidos(conversacion.id)
                    val contador = RetrofitClient.apiService.contarMensajesNoLeidos()
                    if (contador.isSuccessful) onLeidos(contador.body()?.total?.toInt() ?: 0)
                } else if (response.code() in 500..599) {
                    mensajeEstado = "Conectando…"
                }
            } catch (_: Exception) {
                mensajeEstado = "Conectando…"
            }
        }
        mensajes = emptyList()
        refrescar()
        while (isActive) {
            delay(10_000)
            refrescar()
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(PaletaMovil.Fondo).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = if (seleccionada == null) onVolver else ({ seleccionada = null })) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
            Text(if (seleccionada == null) "Mensajes" else "Conversación",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp))
        }
        mensajeEstado?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp)) }
        if (seleccionada == null) {
            if (cargando) Text("Conectando…")
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                items(conversaciones, key = { it.id }) { c ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable {
                            seleccionada = c
                        },
                        colors = CardDefaults.cardColors(containerColor = PaletaMovil.TarjetaOscura)
                    ) {
                        Column(Modifier.padding(14.dp)) {
                            Text(if (esEntrenador) c.socioNombre ?: "Socio" else c.entrenadorNombre ?: "Entrenador",
                                fontWeight = FontWeight.Bold)
                            c.ultimoMensaje?.let { Text(it, maxLines = 1, color = PaletaMovil.TextoSecundario) }
                            if (c.noLeidos > 0) Text("${c.noLeidos} sin leer", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        } else {
            LazyColumn(Modifier.weight(1f), reverseLayout = false) {
                items(mensajes, key = { it.id }) { m ->
                    val propio = m.autorRol?.contains(if (esEntrenador) "ENTRENADOR" else "SOCIO") == true
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (propio) Arrangement.End else Arrangement.Start) {
                        Surface(
                            color = if (propio) MaterialTheme.colorScheme.primary else PaletaMovil.Campo,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.widthIn(max = 280.dp)
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Text(m.texto)
                                m.leidoEn?.let { Text("Leído", style = MaterialTheme.typography.labelSmall) }
                            }
                        }
                    }
                }
            }
            if (!seleccionada!!.activa) {
                Text("Conversación en solo lectura", color = PaletaMovil.TextoSecundario)
            } else {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    OutlinedTextField(
                        value = texto,
                        onValueChange = { if (it.length <= 1000) texto = it },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("Mensaje") }
                    )
                    IconButton(enabled = texto.trim().isNotEmpty(), onClick = {
                        val textoEnviar = texto.trim()
                        texto = ""
                        scope.launch {
                            try {
                                val response = RetrofitClient.apiService.enviarMensaje(
                                    seleccionada!!.id,
                                    EnviarMensajeRequest(textoEnviar)
                                )
                                if (!response.isSuccessful) {
                                    mensajeEstado = if (response.code() in 500..599) "Conectando…" else "Falló el envío"
                                    texto = textoEnviar
                                } else {
                                    mensajeEstado = null
                                    val m = response.body()
                                    if (m != null) mensajes = mensajes + m
                                }
                            } catch (_: Exception) {
                                mensajeEstado = "Conectando…"
                                texto = textoEnviar
                            }
                        }
                    }) {
                        Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar")
                    }
                }
            }
        }
    }
}
