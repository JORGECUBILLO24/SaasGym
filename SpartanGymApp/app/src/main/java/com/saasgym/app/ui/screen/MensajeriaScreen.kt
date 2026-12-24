package com.saasgym.app.ui.screen

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.saasgym.app.network.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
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
    api: SaasGymApi = RetrofitClient.apiService,
    /** La barra inferior de la app: se ve en la lista y se oculta solo dentro de un chat. */
    barra: (@Composable () -> Unit)? = null
) {
    var conversaciones by remember { mutableStateOf<List<ConversacionResponse>>(emptyList()) }
    var seleccionada by remember { mutableStateOf<ConversacionResponse?>(null) }
    var cargando by remember { mutableStateOf(true) }
    var mensajeEstado by remember { mutableStateOf<String?>(null) }
    // Que todavía no haya con quién hablar no es un fallo: se explica como una pantalla vacía.
    var sinEntrenador by remember { mutableStateOf<String?>(null) }
    // Lo escrito en cada chat vive aquí, y se borra solo cuando el mensaje salió: volver a la lista
    // mientras se envía, o que falle, no lo pierde.
    var borradores by rememberSaveable { mutableStateOf(emptyMap<String, String>()) }
    var enviando by remember { mutableStateOf(emptySet<String>()) }
    val scope = rememberCoroutineScope()
    val espera = remember { EsperaPantalla() }
    var jalado by remember { mutableStateOf(false) }
    var ocupado by remember { mutableStateOf(false) } // una sola carga a la vez, también mientras espera

    fun enviar(chatId: String, alEnviarse: (MensajeConversacionResponse) -> Unit) {
        val texto = borradores[chatId].orEmpty().trim()
        if (texto.isEmpty() || chatId in enviando) return
        enviando = enviando + chatId
        scope.launch {
            try {
                val response = api.enviarMensaje(chatId, EnviarMensajeRequest(texto))
                if (response.isSuccessful) {
                    borradores = borradores - chatId
                    mensajeEstado = null
                    response.body()?.let(alEnviarse)
                } else {
                    mensajeEstado = if (response.code() in 500..599) "Conectando…" else detalleDeError(response.errorBody()?.string()) ?: "Falló el envío"
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                mensajeEstado = "Conectando…"
            } finally {
                enviando = enviando - chatId
            }
        }
    }

    /** Devuelve true si el servidor no contestó: entonces conviene esperarlo. */
    suspend fun pedirLista(): Boolean {
        var sinServidor = false
        try {
            cargando = true
            sinEntrenador = null
            if (esEntrenador) {
                val response = api.listarConversaciones()
                if (response.isSuccessful) { conversaciones = response.body().orEmpty(); mensajeEstado = null }
                else if (response.code() == 400) mensajeEstado = "Datos inválidos"
                else { sinServidor = response.code() in 500..599; mensajeEstado = if (sinServidor) "Conectando…" else "No se pudo cargar" }
            } else {
                val abierta = api.abrirConversacion()
                if (abierta.isSuccessful && abierta.body() != null) {
                    conversaciones = listOf(abierta.body()!!)
                    mensajeEstado = null
                } else if (abierta.code() in 500..599) {
                    sinServidor = true
                    mensajeEstado = "Conectando…"
                } else {
                    val motivo = detalleDeError(abierta.errorBody()?.string())
                    // 400 es la regla del gimnasio: sin entrenador, desactivado o de otra sucursal.
                    if (abierta.code() == 400 && motivo != null) { sinEntrenador = motivo; mensajeEstado = null }
                    else mensajeEstado = motivo ?: "No se pudo abrir la conversación"
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            sinServidor = true
            mensajeEstado = "Conectando…"
        } finally {
            cargando = false
        }
        return sinServidor
    }

    suspend fun cargarLista() {
        try {
            ocupado = true
            if (!pedirLista()) return
            val fallo = espera.esperar(api::salud)
            if (fallo == null) pedirLista() else mensajeEstado = fallo
        } finally {
            jalado = false
            ocupado = false
        }
    }

    // También al volver de un chat, para que «sin leer» quede al día.
    LaunchedEffect(esEntrenador, seleccionada == null) { if (seleccionada == null) cargarLista() }

    val volver = { if (seleccionada == null) onVolver() else { seleccionada = null; mensajeEstado = null } }
    BackHandler(onBack = volver)

    // safeDrawing incluye el teclado: el encabezado y el campo de texto quedan siempre a la vista.
    val conBarra = barra != null && seleccionada == null
    Column(Modifier.fillMaxSize().background(PaletaMovil.Fondo)) {
    // Con la barra abajo, ella misma respeta los botones del teléfono.
    val margenes = if (conBarra) WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal) else WindowInsets.safeDrawing
    Column(modifier = Modifier.weight(1f).fillMaxWidth().windowInsetsPadding(margenes).padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = volver) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Volver")
            }
            Text(if (seleccionada == null) "Mensajes" else "Conversación",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp))
        }
        mensajeEstado?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(8.dp)) }
        if (seleccionada == null) {
            espera.lleva?.let { AvisoActivando(it) }
            if (cargando && conversaciones.isEmpty()) Text("Conectando…")
            Recargable(
                activo = true,
                recargando = jalado,
                onRecargar = { if (!ocupado) { jalado = true; scope.launch { cargarLista() } } },
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
                sinEntrenador?.let { motivo ->
                    item {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Todavía no puedes escribir", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(6.dp))
                            Text(motivo, color = PaletaMovil.TextoSecundario, textAlign = TextAlign.Center)
                        }
                    }
                }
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
            }
        } else {
            val conversacion = seleccionada!!
            key(conversacion.id) {
                Chat(
                    conversacion, esEntrenador, api,
                    texto = borradores[conversacion.id].orEmpty(),
                    enviando = conversacion.id in enviando,
                    onTexto = { borradores = borradores + (conversacion.id to it) },
                    onEnviar = { alEnviarse -> enviar(conversacion.id, alEnviarse) },
                    onEstado = { mensajeEstado = it },
                    onLeidos = onLeidos
                )
            }
        }
    }
    if (conBarra) barra?.invoke()
    }
}

@Composable
private fun ColumnScope.Chat(
    conversacion: ConversacionResponse,
    esEntrenador: Boolean,
    api: SaasGymApi,
    texto: String,
    enviando: Boolean,
    onTexto: (String) -> Unit,
    onEnviar: (alEnviarse: (MensajeConversacionResponse) -> Unit) -> Unit,
    onEstado: (String?) -> Unit,
    onLeidos: (Int) -> Unit
) {
    var mensajes by remember { mutableStateOf<List<MensajeConversacionResponse>>(emptyList()) }
    var marcados by remember { mutableStateOf<Set<String>>(emptySet()) }
    // Falso hasta quedar donde empieza a leerse: lo que se dibuja antes nadie lo vio.
    var ubicado by remember { mutableStateOf(false) }
    var seguirAlFinal by remember { mutableStateOf(false) }
    val lista = rememberLazyListState()
    val ciclo = LocalLifecycleOwner.current.lifecycle

    fun faltaVer(m: MensajeConversacionResponse) = !m.esPropio(esEntrenador) && m.leidoEn == null && m.id !in marcados

    fun recienVistos(): List<String> {
        if (!ubicado) return emptyList()
        // Entero, o tan largo que llena la lista: uno que apenas asoma todavía no se leyó.
        val vista = lista.layoutInfo
        val enPantalla = vista.visibleItemsInfo.filter {
            val fin = it.offset + it.size
            (it.offset >= vista.viewportStartOffset && fin <= vista.viewportEndOffset) ||
                (it.offset <= vista.viewportStartOffset && fin >= vista.viewportEndOffset)
        }.map { it.key }.toSet()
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
        try {
            lista.scrollToItem(mensajes.indexOfFirst(::faltaVer).takeIf { it >= 0 } ?: mensajes.lastIndex)
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive() // Si no se salió del chat, ganó el dedo: manda lo que esté mirando.
        }
        ubicado = true
    }

    LaunchedEffect(Unit) {
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) { snapshotFlow { recienVistos() }.collect { marcarVistos() } }
    }

    // Si se abre el teclado (o crece lo que se escribe), lo último que se veía sigue encima del campo.
    LaunchedEffect(Unit) {
        var antes = 0
        snapshotFlow { lista.layoutInfo.viewportSize.height }.collect { alto ->
            val falta = antes - alto
            antes = alto
            if (ubicado && falta > 0) try {
                lista.scrollBy(falta.toFloat())
            } catch (_: CancellationException) {
                currentCoroutineContext().ensureActive() // Ganó el dedo.
            }
        }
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
            onValueChange = { if (it.length <= 1000) onTexto(it) },
            readOnly = enviando,
            modifier = Modifier.weight(1f),
            placeholder = { Text("Mensaje") }
        )
        IconButton(enabled = texto.isNotBlank() && !enviando, onClick = {
            onEnviar { enviado ->
                seguirAlFinal = true
                mensajes = unirMensajes(mensajes, listOf(enviado))
            }
        }) {
            Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = if (enviando) "Enviando" else "Enviar")
        }
    }
}
