package com.saasgym.app.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.saasgym.app.network.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val CADA_CUANTO_MS = 10_000L

private fun MensajeConversacionResponse.esPropio(esEntrenador: Boolean) =
    autorRol?.contains(if (esEntrenador) "ENTRENADOR" else "SOCIO") == true

/**
 * Desde cuándo pedir lo nuevo: el último mensaje de la otra persona. Con uno propio se saltarían los
 * que ella mandó antes y todavía no habían llegado.
 */
private fun horaDelUltimoAjeno(mensajes: List<MensajeConversacionResponse>, esEntrenador: Boolean): String? =
    mensajes.lastOrNull { !it.esPropio(esEntrenador) }?.enviadoEn

/** Une lo que ya estaba con lo que llegó, sin repetir y por hora. Lo que llega trae el «leído» al día. */
private fun unirMensajes(
    actuales: List<MensajeConversacionResponse>,
    llegados: List<MensajeConversacionResponse>
): List<MensajeConversacionResponse> =
    // Sin la Z final, "…:05" queda antes que "…:05.2": la API omite los decimales en cero.
    (actuales.associateBy { it.id } + llegados.associateBy { it.id }).values.sortedBy { it.enviadoEn.orEmpty().removeSuffix("Z") }

@Composable
fun MensajeriaScreen(
    esEntrenador: Boolean,
    onVolver: () -> Unit,
    onLeidos: (Int) -> Unit = {},
    api: SaasGymApi = RetrofitClient.apiService
) {
    var conversaciones by remember { mutableStateOf<List<ConversacionResponse>>(emptyList()) }
    var seleccionada by remember { mutableStateOf<ConversacionResponse?>(null) }
    var cargando by remember { mutableStateOf(true) }
    var mensajeEstado by remember { mutableStateOf<String?>(null) }

    suspend fun cargarLista() {
        try {
            cargando = true
            if (esEntrenador) {
                val response = api.listarConversaciones()
                if (response.isSuccessful) { conversaciones = response.body().orEmpty(); mensajeEstado = null }
                else if (response.code() == 400) mensajeEstado = "Datos inválidos"
                else mensajeEstado = if (response.code() in 500..599) "Conectando…" else "No se pudo cargar"
            } else {
                val abierta = api.abrirConversacion()
                if (abierta.isSuccessful && abierta.body() != null) {
                    conversaciones = listOf(abierta.body()!!)
                    mensajeEstado = null
                } else if (abierta.code() in 500..599) {
                    mensajeEstado = "Conectando…"
                } else {
                    mensajeEstado = detalleDeError(abierta.errorBody()?.string()) ?: "No se pudo abrir la conversación"
                }
            }
        } catch (_: Exception) {
            mensajeEstado = "Conectando…"
        } finally {
            cargando = false
        }
    }

    // También al volver de un chat, para que «sin leer» quede al día.
    LaunchedEffect(esEntrenador, seleccionada == null) { if (seleccionada == null) cargarLista() }

    Column(modifier = Modifier.fillMaxSize().background(PaletaMovil.Fondo).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = if (seleccionada == null) onVolver else ({ seleccionada = null; mensajeEstado = null })) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
            Text(if (seleccionada == null) "Mensajes" else "Conversación",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp))
        }
        mensajeEstado?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp)) }
        if (seleccionada == null) {
            if (cargando && conversaciones.isEmpty()) Text("Conectando…")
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
            val conversacion = seleccionada!!
            key(conversacion.id) { Chat(conversacion, esEntrenador, api, onEstado = { mensajeEstado = it }, onLeidos = onLeidos) }
        }
    }
}

@Composable
private fun ColumnScope.Chat(
    conversacion: ConversacionResponse,
    esEntrenador: Boolean,
    api: SaasGymApi,
    onEstado: (String?) -> Unit,
    onLeidos: (Int) -> Unit
) {
    var mensajes by remember { mutableStateOf<List<MensajeConversacionResponse>>(emptyList()) }
    var marcados by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Falso hasta quedar donde empieza a leerse: lo que se dibuja antes nadie lo vio.
    var ubicado by remember { mutableStateOf(false) }
    var seguirAlFinal by remember { mutableStateOf(false) }
    var texto by remember { mutableStateOf("") }
    val lista = rememberLazyListState()
    val ciclo = LocalLifecycleOwner.current.lifecycle
    val scope = rememberCoroutineScope()

    fun faltaVer(m: MensajeConversacionResponse) = !m.esPropio(esEntrenador) && m.leidoEn == null && m.id !in marcados

    fun recienVistos(): List<String> {
        if (!ubicado) return emptyList()
        val enPantalla = lista.layoutInfo.visibleItemsInfo.map { it.key }.toSet()
        return mensajes.filter { faltaVer(it) && it.id in enPantalla }.map { it.id }
    }

    suspend fun marcarVistos() {
        val vistos = recienVistos()
        if (vistos.isEmpty()) return
        try {
            if (!api.marcarMensajesLeidos(conversacion.id, MarcarLeidosRequest(vistos)).isSuccessful) return
            marcados = marcados + vistos
            val contador = api.contarMensajesNoLeidos()
            if (contador.isSuccessful) onLeidos(contador.body()?.total?.toInt() ?: 0)
        } catch (_: Exception) {
            // Quedan sin leer; se vuelve a intentar con la próxima consulta.
        }
    }

    suspend fun refrescar() {
        try {
            val response = api.listarMensajes(conversacion.id, horaDelUltimoAjeno(mensajes, esEntrenador))
            if (response.isSuccessful) {
                seguirAlFinal = !lista.canScrollForward
                mensajes = unirMensajes(mensajes, response.body().orEmpty())
                onEstado(null)
                marcarVistos()
            } else if (response.code() in 500..599) {
                onEstado("Conectando…")
            }
        } catch (e: CancellationException) {
            throw e // Se salió del chat: no es un fallo de red.
        } catch (_: Exception) {
            onEstado("Conectando…")
        }
    }

    // Con la app en segundo plano no se consulta: nadie está viendo la pantalla.
    LaunchedEffect(Unit) {
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                refrescar()
                delay(CADA_CUANTO_MS)
            }
        }
    }

    // Se abre por el primero sin leer. Después solo se mueve si ya se estaba al final.
    LaunchedEffect(mensajes.size) {
        if (mensajes.isEmpty() || (ubicado && !seguirAlFinal)) return@LaunchedEffect
        lista.scrollToItem(mensajes.indexOfFirst(::faltaVer).takeIf { it >= 0 } ?: mensajes.lastIndex)
        ubicado = true
    }

    LaunchedEffect(Unit) {
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) { snapshotFlow { recienVistos() }.collect { marcarVistos() } }
    }

    LazyColumn(Modifier.weight(1f), state = lista) {
        items(mensajes, key = { it.id }) { m ->
            val propio = m.esPropio(esEntrenador)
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
    if (!conversacion.activa) {
        Text("Conversación en solo lectura", color = PaletaMovil.TextoSecundario)
        return
    }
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
                    val response = api.enviarMensaje(conversacion.id, EnviarMensajeRequest(textoEnviar))
                    if (response.isSuccessful) {
                        onEstado(null)
                        seguirAlFinal = true
                        response.body()?.let { mensajes = unirMensajes(mensajes, listOf(it)) }
                    } else {
                        onEstado(if (response.code() in 500..599) "Conectando…" else detalleDeError(response.errorBody()?.string()) ?: "Falló el envío")
                        texto = textoEnviar
                    }
                } catch (_: Exception) {
                    onEstado("Conectando…")
                    texto = textoEnviar
                }
            }
        }) {
            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = "Enviar")
        }
    }
}
