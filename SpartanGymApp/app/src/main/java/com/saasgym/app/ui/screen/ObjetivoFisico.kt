package com.saasgym.app.ui.screen

import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Rect
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material.icons.rounded.Calculate
import com.saasgym.app.network.codigoDeError
import com.saasgym.app.network.SessionStore
import com.saasgym.app.entrenamiento.enUnidad
import com.saasgym.app.entrenamiento.aKilos
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.datos.DatosLocales
import androidx.compose.runtime.ReadOnlyComposable
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.material.icons.rounded.Female
import androidx.compose.material.icons.rounded.Male
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import kotlin.math.roundToInt
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.SportsGymnastics
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.EstadoObjetivoResponse
import com.saasgym.app.network.ObjetivoFisicoRequest
import com.saasgym.app.network.ObjetivoFisicoResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SaasGymApi
import com.saasgym.app.network.mensajeDeError
import com.saasgym.app.ui.theme.FuenteTitulo
import com.saasgym.app.util.prepararFotoParaAnalisis
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

internal val SEXOS = listOf("MASCULINO" to "Hombre", "FEMENINO" to "Mujer")
internal val ACTIVIDADES = listOf(
    "SEDENTARIA" to "No entreno",
    "LIGERA" to "1-2 días",
    "MODERADA" to "3-4 días",
    "INTENSA" to "5-6 días",
    "MUY_INTENSA" to "Diario"
)

/** Los tres objetivos que se eligen antes de la foto. */
internal data class OpcionObjetivo(val valor: String, val titulo: String, val detalle: String, val icono: ImageVector)

internal val OBJETIVOS = listOf(
    OpcionObjetivo("BAJAR_PESO", "Bajar de peso", "Perder grasa cuidando el músculo", Icons.Rounded.LocalFireDepartment),
    OpcionObjetivo("GANAR_MUSCULO", "Ganar músculo", "Más masa y fuerza", Icons.Rounded.FitnessCenter),
    OpcionObjetivo("CUERPO_ATLETICO", "Cuerpo atlético", "Definido, ágil y con resistencia", Icons.Rounded.SportsGymnastics)
)

internal fun nombreObjetivo(valor: String?): String = OBJETIVOS.firstOrNull { it.valor == valor }?.titulo ?: "Sin objetivo"

/**
 * Valida los datos iniciales antes de pasar al objetivo, con los mismos rangos que el
 * servidor. Devuelve el mensaje de error o null si todo está bien.
 */
internal fun validarDatosIniciales(
    altura: String, peso: String, edad: String, sexo: String?, brazo: String, cintura: String, unidad: Unidad = Unidad.KG
): String? {
    val a = leerNumero(altura) ?: return "Escribe tu altura en centímetros."
    if (a < 120 || a > 230) return "La altura debe estar entre 120 y 230 cm."
    val p = leerNumero(peso)?.let { aKilos(it, unidad) } ?: return "Escribe tu peso en ${unidad.hablada}."
    if (p < 30 || p > 300) return "El peso debe estar entre ${if (unidad == Unidad.KG) "30 y 300 kg" else "66 y 661 lb"}."
    val e = edad.trim().toIntOrNull() ?: return "Escribe tu edad."
    if (e < 14 || e > 100) return "La edad debe estar entre 14 y 100 años."
    val imc = p / ((a / 100) * (a / 100))
    if (imc < 12 || imc > 70) return "Revisa tu peso y tu altura: con esos datos el IMC sería ${String.format(Locale.ROOT, "%.1f", imc)}."
    if (sexo == null) return "Elige hombre o mujer: las fórmulas son distintas."
    if (brazo.isNotBlank() && (leerNumero(brazo) ?: 0.0) !in 15.0..70.0) return "El brazo debe estar entre 15 y 70 cm."
    if (cintura.isNotBlank() && (leerNumero(cintura) ?: 0.0) !in 40.0..200.0) return "La cintura debe estar entre 40 y 200 cm."
    return null
}

/** Lo que habría pesado si el número escrito eran libras; null dentro del IMC esperable. */
private data class DudaDePeso(val convertido: Double?, val error: String?)

/** Con IMC menor de 16 o mayor de 40 se pregunta antes de seguir: lo típico es haber escrito libras. */
private fun dudaDePeso(altura: String, peso: String, error: String?): DudaDePeso? {
    if (error != null && !error.startsWith("Revisa tu peso")) return null
    val a = leerNumero(altura) ?: return null
    val p = leerNumero(peso) ?: return null
    val imc = p / ((a / 100) * (a / 100))
    if (imc in 16.0..40.0) return null
    val convertido = Math.round(p * 0.45359237 * 10) / 10.0
    return DudaDePeso(convertido.takeIf { it in 30.0..300.0 }, error)
}

/** Lo que aparece en lugar del botón se trae a la vista, con sitio para la barra de abajo. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ALaVista(contenido: @Composable () -> Unit) {
    val pedido = remember { BringIntoViewRequester() }
    var tamano by remember { mutableStateOf(IntSize.Zero) }
    val barra = with(LocalDensity.current) { 140.dp.toPx() }
    Box(Modifier.bringIntoViewRequester(pedido).onSizeChanged { tamano = it }) { contenido() }
    LaunchedEffect(tamano) {
        if (tamano != IntSize.Zero) pedido.bringIntoView(Rect(0f, 0f, tamano.width.toFloat(), tamano.height + barra))
    }
}

/** De dónde sale la grasa mostrada, en palabras del socio. */
internal fun textoMetodoGrasa(metodo: String?): String = when (metodo) {
    "RFM" -> "con tu cintura (fórmula RFM)"
    "FOTO" -> "estimada con tu foto"
    else -> "estimada con tu IMC"
}

/**
 * Mi objetivo: 1) datos iniciales, 2) objetivo, 3) foto. El resultado lo ve también el
 * entrenador (sin la foto) para armar la rutina.
 */
@Composable
internal fun ObjetivoFisicoUsuario(
    onVolver: () -> Unit,
    onRegistrado: () -> Unit,
    conEntrenador: Boolean = false,
    api: SaasGymApi = RetrofitClient.apiService,
    planesConFoto: List<String> = emptyList(),
    onVerPlanes: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var estado by remember { mutableStateOf<EstadoObjetivoResponse?>(null) }
    var cargado by remember { mutableStateOf(false) }
    var recarga by remember { mutableIntStateOf(0) }
    // -1: ver resultado; 0: datos; 1: objetivo; 2: foto.
    var paso by rememberSaveable { mutableIntStateOf(-1) }
    var altura by rememberSaveable { mutableStateOf("") }
    var peso by rememberSaveable { mutableStateOf("") }
    var edad by rememberSaveable { mutableStateOf("") }
    var sexo by rememberSaveable { mutableStateOf<String?>(null) }
    var actividad by rememberSaveable { mutableStateOf("MODERADA") }
    var brazo by rememberSaveable { mutableStateOf("") }
    var cintura by rememberSaveable { mutableStateOf("") }
    var objetivo by rememberSaveable { mutableStateOf<String?>(null) }
    var precargado by rememberSaveable { mutableStateOf(false) }
    var enviando by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf<String?>(null) }
    var duda by remember { mutableStateOf<DudaDePeso?>(null) }
    val unidad = unidadDelSocio()
    fun cambiarUnidad(nueva: Unidad) {
        if (nueva == unidad) return
        // Lo ya escrito se convierte, no se reinterpreta.
        leerNumero(peso)?.let { peso = numeroCorto(enUnidad(aKilos(it, unidad), nueva)) }
        duda = null
        val cuenta = SessionStore.ultimaCuenta(context) ?: return
        val datos = DatosLocales.de(context)
        datos.alcance.launch { datos.registro.elegirUnidad(cuenta, nueva) }
    }

    LaunchedEffect(recarga) {
        try {
            val r = api.estadoObjetivoFisico()
            if (r.isSuccessful) estado = r.body() else mensaje = mensajeDeError(r.errorBody()?.string()) ?: motivoFallo(r.code())
        } catch (_: Exception) {
            mensaje = motivoFallo(null)
        }
        cargado = true
    }
    val ultimo = estado?.ultimo
    // Con IMC menor de 16 no hay números: solo la recomendación (la API la manda en lugar del objetivo).
    val sinNumeros = estado?.recomendacion ?: ultimo?.takeIf { (it.imc ?: 99.0) < 16 }?.let { VE_A_UN_PROFESIONAL }
    val hayResumen = ultimo != null || sinNumeros != null
    val sinIa = estado?.iaDisponible == false
    val totalPasos = if (sinIa) 2 else 3
    // Sin objetivo previo se empieza directo por los datos.
    LaunchedEffect(cargado, ultimo?.id) {
        // Se mira `estado` aquí dentro: un valor calculado antes puede ser el de antes de cargar.
        if (cargado && estado?.ultimo == null && estado?.recomendacion == null && paso == -1) paso = 0
        if (ultimo != null && !precargado) {
            altura = ultimo.alturaCm?.let(::numeroCorto).orEmpty()
            edad = ultimo.edad?.toString().orEmpty()
            sexo = ultimo.sexo
            actividad = ultimo.actividad ?: actividad
            objetivo = ultimo.objetivo
            precargado = true
        }
    }

    fun enviar(uri: Uri?) {
        if (enviando) return
        enviando = true
        mensaje = null
        scope.launch {
            try {
                val dataUrl = if (uri == null) null else try {
                    withContext(Dispatchers.IO) { prepararFotoParaAnalisis(context, uri) }
                } catch (_: Exception) {
                    mensaje = "No se pudo leer la foto. Tómala de nuevo."
                    return@launch
                }
                val r = api.registrarObjetivoFisico(
                    ObjetivoFisicoRequest(
                        alturaCm = leerNumero(altura)!!, pesoKg = aKilos(leerNumero(peso)!!, unidad), edad = edad.trim().toInt(),
                        sexo = sexo!!, actividad = actividad, brazoCm = leerNumero(brazo), cinturaCm = leerNumero(cintura),
                        objetivo = objetivo!!, foto = dataUrl
                    )
                )
                if (r.isSuccessful && r.body() != null) {
                    paso = -1
                    peso = ""
                    recarga++
                    onRegistrado()
                } else {
                    val cuerpo = r.errorBody()?.string()
                    if (codigoDeError(cuerpo) == "PESO_MUY_BAJO") {
                        // El peso quedó guardado; al recargar llega la recomendación.
                        paso = -1
                        peso = ""
                        recarga++
                        onRegistrado()
                    } else {
                        mensaje = mensajeDeError(cuerpo) ?: motivoFallo(r.code())
                    }
                }
            } catch (_: Exception) {
                mensaje = motivoFallo(null)
            } finally {
                uri?.let { borrarFotoTemporal(context, it) }
                enviando = false
            }
        }
    }
    val camara = rememberCamara(onFoto = { enviar(it) }, onError = { mensaje = it })
    // Atrás del teléfono vuelve al paso anterior del asistente, no sale de la pantalla.
    BackHandler(enabled = !enviando && (paso > 0 || (paso == 0 && hayResumen))) {
        mensaje = null
        if (paso > 0) paso-- else paso = -1
    }

    Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BotonVolver { if (paso > 0) paso-- else if (paso == 0 && hayResumen) paso = -1 else onVolver() }
        SeccionHeader("Mi objetivo", if (paso >= 0) listOf("Tus datos", "Tu objetivo", "Tu foto")[paso.coerceIn(0, 2)] + " · paso ${paso + 1} de $totalPasos" else if (conEntrenador) "Lo ve tu entrenador para tu rutina" else "Sirve para armar tu rutina")
        if (!cargado) { Cargando("Cargando…"); return@Column }
        if (paso >= 0) PasosAsistente(paso, totalPasos)

        // Cada paso entra deslizándose desde el lado hacia el que se avanza.
        AnimatedContent(
            targetState = paso,
            transitionSpec = {
                val avanza = targetState > initialState
                (slideInHorizontally(tween(320)) { if (avanza) it / 2 else -it / 2 } + fadeIn(tween(320))) togetherWith
                    (slideOutHorizontally(tween(260)) { if (avanza) -it / 2 else it / 2 } + fadeOut(tween(200)))
            },
            label = "paso"
        ) { pasoActual ->
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        when (pasoActual) {
            -1 -> if (hayResumen) {
                if (sinNumeros != null) {
                    Tarjeta {
                        Text("Habla con un profesional", color = PaletaMovil.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(sinNumeros, color = PaletaMovil.Texto, fontSize = 15.sp, lineHeight = 22.sp)
                    }
                } else if (ultimo != null) {
                    ResultadoObjetivo(ultimo, estado?.rutinaAsignada == true, conEntrenador, unidad)
                    PrimerAvisoEstimacion()
                }
                BotonSecundario("Actualizar mi objetivo", Icons.Rounded.Refresh) { paso = 0 }
            }
            0 -> {
                Entrada(0) {
                    Tarjeta {
                        Text("Tu cuerpo", color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CampoNumero("Altura cm", altura, { altura = it }, Modifier.weight(1f))
                            CampoNumero("Peso ${unidad.simbolo}", peso, { peso = it; duda = null }, Modifier.weight(1f))
                            CampoNumero("Edad", edad, { edad = it }, Modifier.weight(0.8f), decimal = false)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Peso en", color = PaletaMovil.TextoSecundario, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            SelectorUnidad(unidad, ::cambiarUnidad)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            TarjetaSexo("Hombre", Icons.Rounded.Male, sexo == "MASCULINO", Modifier.weight(1f)) { sexo = "MASCULINO" }
                            TarjetaSexo("Mujer", Icons.Rounded.Female, sexo == "FEMENINO", Modifier.weight(1f)) { sexo = "FEMENINO" }
                        }
                    }
                }
                Entrada(1) { Tarjeta { SelectorActividad(actividad) { actividad = it } } }
                Entrada(2) {
                    PanelPlegable(
                        "Medidas (opcional)",
                        listOfNotNull(brazo.ifBlank { null }?.let { "Brazo $it cm" }, cintura.ifBlank { null }?.let { "Cintura $it cm" })
                            .joinToString(" · ").ifBlank { "Con la cintura la grasa sale más precisa" },
                        Icons.Rounded.Straighten,
                        abiertoAlInicio = brazo.isNotBlank() || cintura.isNotBlank()
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            CampoNumero("Brazo cm", brazo, { brazo = it }, Modifier.weight(1f))
                            CampoNumero("Cintura cm", cintura, { cintura = it }, Modifier.weight(1f))
                        }
                    }
                }
                mensaje?.let { Mensaje(it, esError = true) }
                val pregunta = duda
                if (pregunta == null) {
                    BotonPrincipal("Siguiente", null) {
                        val error = validarDatosIniciales(altura, peso, edad, sexo, brazo, cintura, unidad)
                        duda = if (unidad == Unidad.KG) dudaDePeso(altura, peso, error) else null
                        mensaje = if (duda == null) error else null
                        if (duda == null && error == null) paso = 1
                    }
                } else {
                    ALaVista {
                    Tarjeta {
                        Text("¿El peso eran libras?", color = PaletaMovil.Texto, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("Con $peso kg y $altura cm el resultado sale muy fuera de lo común.",
                            color = PaletaMovil.TextoSuave, fontSize = 14.sp, lineHeight = 20.sp)
                        pregunta.convertido?.let { kilos ->
                            BotonPrincipal("Sí, son ${numeroCorto(kilos)} kg", null) {
                                peso = numeroCorto(kilos)
                                duda = null
                                mensaje = validarDatosIniciales(altura, peso, edad, sexo, brazo, cintura)
                                if (mensaje == null) paso = 1
                            }
                        }
                        BotonSecundario("No, son kilos", null) {
                            duda = null
                            mensaje = pregunta.error
                            if (pregunta.error == null) paso = 1
                        }
                    }
                    }
                }
            }
            1 -> {
                Text("¿Cuál es tu objetivo?", color = PaletaMovil.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                OBJETIVOS.forEachIndexed { i, o -> Entrada(i) { TarjetaObjetivo(o, objetivo == o.valor) { objetivo = o.valor } } }
                mensaje?.let { Mensaje(it, esError = true) }
                // Sin IA no hay foto que tomar: el objetivo es el último paso.
                when {
                    enviando -> Cargando("Guardando…")
                    sinIa -> { BotonPrincipal("Guardar mi objetivo", null) {
                        if (objetivo == null) mensaje = "Elige tu objetivo." else enviar(null)
                    }
                        if (estado?.fotoIncluidaEnPlan == false && planesConFoto.isNotEmpty())
                            FuncionBloqueada("Análisis con foto", planesConFoto, onVerPlanes, "Con tus medidas igual calculamos tu meta.")
                    }
                    else -> BotonPrincipal("Siguiente", null) {
                        if (objetivo == null) mensaje = "Elige tu objetivo." else { mensaje = null; paso = 2 }
                    }
                }
            }
            else -> {
                Tarjeta {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CameraAlt, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text("Foto de cuerpo entero", color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            Text("De frente, ropa deportiva y buena luz", color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
                        }
                    }
                    Text("Objetivo: ${nombreObjetivo(objetivo)}", color = PaletaMovil.TextoSuave, fontSize = 13.sp)
                    Privacidad()
                }
                mensaje?.let { Mensaje(it, esError = true) }
                when {
                    enviando -> Cargando("Analizando y guardando…")
                    else -> BotonPrincipal("Tomar foto y enviar", Icons.Rounded.CameraAlt, onClick = camara)
                }
            }
        }
        }
        }
    }
}

/** Indicador de los 3 pasos: el tramo activo se llena con animación. */
@Composable
private fun PasosAsistente(paso: Int, total: Int) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(total) { i ->
            val lleno by animateFloatAsState(if (i <= paso) 1f else 0f, tween(400), label = "paso$i")
            Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(PaletaMovil.Borde)) {
                Box(Modifier.fillMaxWidth(lleno).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}

/** Escala con resorte al elegir: el toque se siente. */
@Composable
private fun escalaSeleccion(elegido: Boolean): Float =
    animateFloatAsState(if (elegido) 1.03f else 1f, spring(dampingRatio = 0.5f, stiffness = 400f), label = "escala").value

@Composable
private fun TarjetaObjetivo(o: OpcionObjetivo, elegido: Boolean, onClick: () -> Unit) {
    val acento = MaterialTheme.colorScheme.primary
    val fondo by animateColorAsState(if (elegido) acento.copy(alpha = 0.16f) else PaletaMovil.Tarjeta, tween(250), label = "fondoObj")
    val borde by animateColorAsState(if (elegido) acento else PaletaMovil.Borde, tween(250), label = "bordeObj")
    val escala = escalaSeleccion(elegido)
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().graphicsLayer { scaleX = escala; scaleY = escala }
            .semantics { selected = elegido },
        shape = RoundedCornerShape(18.dp), color = fondo, border = BorderStroke(if (elegido) 2.dp else 1.dp, borde)
    ) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(50.dp).clip(CircleShape).background(acento.copy(alpha = if (elegido) 0.28f else 0.12f)), contentAlignment = Alignment.Center) {
                Icon(o.icono, null, tint = if (elegido) MaterialTheme.colorScheme.onPrimary else acento, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(o.titulo, color = PaletaMovil.Texto, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(o.detalle, color = PaletaMovil.TextoSecundario, fontSize = 14.sp)
            }
            AnimatedVisibility(visible = elegido, enter = scaleIn(spring(dampingRatio = 0.45f)) + fadeIn(), exit = scaleOut() + fadeOut()) {
                Icon(Icons.Rounded.CheckCircle, "Elegido", tint = acento, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun TarjetaSexo(texto: String, icono: ImageVector, elegido: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val acento = MaterialTheme.colorScheme.primary
    val fondo by animateColorAsState(if (elegido) acento.copy(alpha = 0.16f) else PaletaMovil.TarjetaOscura, tween(250), label = "fondoSexo")
    val borde by animateColorAsState(if (elegido) acento else PaletaMovil.Borde, tween(250), label = "bordeSexo")
    val escala = escalaSeleccion(elegido)
    Surface(
        onClick = onClick,
        modifier = modifier.heightIn(min = 56.dp).graphicsLayer { scaleX = escala; scaleY = escala }.semantics { selected = elegido },
        shape = RoundedCornerShape(14.dp), color = fondo, border = BorderStroke(if (elegido) 2.dp else 1.dp, borde)
    ) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Icon(icono, null, tint = if (elegido) acento else PaletaMovil.TextoSecundario, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(texto, color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = if (elegido) FontWeight.Bold else FontWeight.Normal)
        }
    }
}

/** Descripción de cada nivel de actividad, para el selector de intensidad. */
internal fun detalleActividad(valor: String): String = when (valor) {
    "SEDENTARIA" -> "Casi no hago ejercicio"
    "LIGERA" -> "Entreno 1 o 2 días por semana"
    "MODERADA" -> "Entreno 3 o 4 días por semana"
    "INTENSA" -> "Entreno 5 o 6 días por semana"
    else -> "Entreno todos los días"
}

/**
 * Nivel de actividad como barras de intensidad (como la señal del teléfono): se toca una
 * barra y se llenan hasta ahí. Una sola idea a la vista en vez de cinco botones sueltos.
 */
@Composable
private fun SelectorActividad(actividad: String, onElegir: (String) -> Unit) {
    val acento = MaterialTheme.colorScheme.primary
    val nivel = ACTIVIDADES.indexOfFirst { it.first == actividad }.coerceAtLeast(0)
    Text("¿Cuánto entrenas?", color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
    Row(Modifier.fillMaxWidth().height(92.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
        ACTIVIDADES.forEachIndexed { i, (valor, etiqueta) ->
            val activa = i <= nivel
            val color by animateColorAsState(if (activa) acento.copy(alpha = 0.45f + 0.55f * (i + 1) / ACTIVIDADES.size) else PaletaMovil.TarjetaOscura,
                tween(300, delayMillis = 40 * i), label = "barra$i")
            val alto by animateFloatAsState(if (i == nivel) 1f else 0.92f, spring(dampingRatio = 0.5f), label = "alto$i")
            Column(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(10.dp))
                    .semantics(mergeDescendants = true) { selected = i == nivel; contentDescription = etiqueta }
                    .clickable { onElegir(valor) },
                verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    Modifier.fillMaxWidth().fillMaxHeight((0.28f + 0.18f * i) * alto)
                        .clip(RoundedCornerShape(10.dp)).background(color)
                        .border(1.dp, if (i == nivel) acento else PaletaMovil.Borde, RoundedCornerShape(10.dp))
                )
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ACTIVIDADES.forEachIndexed { i, (_, etiqueta) ->
            Text(etiqueta.substringBefore(" días").replace("No entreno", "0"), color = if (i == nivel) PaletaMovil.Texto else PaletaMovil.TextoSecundario,
                fontSize = 12.sp, fontWeight = if (i == nivel) FontWeight.Bold else FontWeight.Normal,
                modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
    AnimatedContent(targetState = actividad, transitionSpec = { (fadeIn(tween(220)) + slideInVertically { it / 2 }) togetherWith fadeOut(tween(120)) }, label = "detalleActividad") {
        Text(detalleActividad(it), color = PaletaMovil.TextoSuave, fontSize = 15.sp)
    }
}

@Composable
private fun ResultadoObjetivo(o: ObjetivoFisicoResponse, rutinaAsignada: Boolean, conEntrenador: Boolean, unidad: Unidad) {
    val meta = metaVisible(o)
    val mantiene = sinDeficit(o)
    fun peso(kg: Double?) = kg?.let { "${numeroCorto(enUnidad(it, unidad))} ${unidad.simbolo}" } ?: "—"
    val acento = MaterialTheme.colorScheme.primary
    val opcion = OBJETIVOS.firstOrNull { it.valor == o.objetivo }

    // 1. Lo esencial: qué buscas y en qué va tu rutina.
    Entrada(0) {
        Surface(shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, acento.copy(alpha = 0.35f)), color = Color.Transparent) {
            Column(
                Modifier.fillMaxWidth()
                    .background(Brush.linearGradient(listOf(acento.copy(alpha = 0.28f), PaletaMovil.Tarjeta)))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(56.dp).clip(CircleShape).background(acento.copy(alpha = 0.22f)), contentAlignment = Alignment.Center) {
                        Icon(opcion?.icono ?: Icons.Rounded.Flag, null, tint = PaletaMovil.Texto, modifier = Modifier.size(28.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Tu objetivo", color = PaletaMovil.TextoSuave, fontSize = 14.sp)
                        Text(nombreObjetivo(o.objetivo), color = PaletaMovil.Texto, fontSize = 28.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
                    }
                }
                EstadoRutina(rutinaAsignada, conEntrenador, conFoto = o.conFoto == true)
            }
        }
    }

    // 2. Las dos cifras clave, lado a lado: la meta del día (la que usa Comidas) y la grasa.
    Entrada(1) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniTarjeta(Modifier.weight(1f)) {
                Text("Meta diaria", color = PaletaMovil.TextoSecundario, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text(meta?.let { kcalAprox(it.kcal).conMayuscula() } ?: "—", color = PaletaMovil.Texto, fontSize = 26.sp,
                    lineHeight = 30.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
                Text("al día", color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
                Spacer(Modifier.weight(1f))
                Text(estrategiaCorta(o.objetivo, mantiene), color = PaletaMovil.TextoSuave, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            MiniTarjeta(Modifier.weight(1f), centrada = true) {
                AnilloGrasa(o.grasaCorporalPct ?: 0.0, o.categoriaGrasa?.let { colorGrasa(it) } ?: acento)
                o.categoriaGrasa?.let { EstadoSuave(it, colorGrasa(it)) }
            }
        }
    }

    // El porqué de no bajar calorías y el aviso van junto a los números, a la vista.
    if (mantiene) Tarjeta {
        Text(if ((o.edad ?: 99) < 18) AVISO_MENOR else AVISO_BAJO_PESO, color = PaletaMovil.Texto, fontSize = 14.sp, lineHeight = 20.sp)
    }
    AvisoEstimacion(o.imc)

    // 3. Peso e IMC juntos: la escala explica el número sin más texto.
    Entrada(2) {
        Tarjeta {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(numeroCorto(o.pesoKg?.let { enUnidad(it, unidad) }), color = PaletaMovil.Texto, fontSize = 30.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(4.dp))
                Text(unidad.simbolo, color = PaletaMovil.TextoSecundario, fontSize = 14.sp, modifier = Modifier.padding(bottom = 5.dp))
                Spacer(Modifier.weight(1f))
                if (o.pesoSaludableMinKg != null && o.pesoSaludableMaxKg != null) {
                    Text("Saludable: ${numeroCorto(enUnidad(o.pesoSaludableMinKg, unidad))}–${peso(o.pesoSaludableMaxKg)}",
                        color = PaletaMovil.TextoSecundario, fontSize = 13.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            o.imc?.let { EscalaImc(it, o.categoriaImc.orEmpty()) }
        }
    }

    // 4. El detalle, en una sola tarjeta con filas que se abren.
    val filas = mutableListOf<@Composable () -> Unit>()
    filas += {
        FilaPlegable("Tus medidas", "IMC ${numeroCorto(o.imc)} · masa magra ${peso(o.masaMagraKg)}", Icons.Rounded.Straighten) {
            FilaDato("Altura", "${numeroCorto(o.alturaCm)} cm")
            FilaDato("Peso", peso(o.pesoKg))
            o.brazoCm?.let { FilaDato("Brazo", "${numeroCorto(it)} cm") }
            o.cinturaCm?.let { FilaDato("Cintura", "${numeroCorto(it)} cm") }
            FilaDato("IMC", "${numeroCorto(o.imc)} · ${o.categoriaImc ?: ""}")
            if (o.pesoSaludableMinKg != null && o.pesoSaludableMaxKg != null) {
                FilaDato("Peso saludable", "${numeroCorto(enUnidad(o.pesoSaludableMinKg, unidad))}–${peso(o.pesoSaludableMaxKg)}")
            }
            FilaDato("Grasa", "${numeroCorto(o.grasaCorporalPct)} %")
            FilaDato("Masa magra", peso(o.masaMagraKg))
            Text("La grasa está ${textoMetodoGrasa(o.metodoGrasa)}.", color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
        }
    }
    filas += {
        FilaPlegable("Tus macros del día", "${gramosAprox(meta?.proteinaG)} de proteína · ${gramosAprox(meta?.carbohidratosG)} de carbos", Icons.Rounded.Restaurant) {
            FilaDato("Proteína", gramosAprox(meta?.proteinaG))
            FilaDato("Carbohidratos", gramosAprox(meta?.carbohidratosG))
            FilaDato("Grasas", gramosAprox(meta?.grasasG))
            FilaDato("Gasto diario", o.gastoDiarioKcal?.let(::kcalAprox) ?: "—")
            FilaDato("Metabolismo basal", o.metabolismoBasalKcal?.let(::kcalAprox) ?: "—")
            Text(AVISO_ESTIMACION, color = PaletaMovil.Texto, fontSize = 14.sp, lineHeight = 20.sp)
        }
    }
    o.analisisFoto?.takeIf { !it.observaciones.isNullOrBlank() || !it.zonasPrioritarias.isNullOrEmpty() }?.let { a ->
        filas += {
            FilaPlegable("Lo que vimos en tu foto", a.zonasPrioritarias?.firstOrNull()?.let { "Priorizar: $it" } ?: a.observaciones, Icons.Rounded.Visibility) {
                a.observaciones?.takeIf { it.isNotBlank() }?.let { Text(it, color = PaletaMovil.TextoSuave, fontSize = 15.sp, lineHeight = 21.sp) }
                a.zonasPrioritarias.orEmpty().forEach { zona ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(acento))
                        Spacer(Modifier.width(10.dp))
                        Text(zona, color = PaletaMovil.Texto, fontSize = 15.sp)
                    }
                }
                Text("Tu entrenador ve este texto, nunca la foto.", color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
            }
        }
    }
    if (o.avisos.orEmpty().isNotEmpty()) {
        filas += {
            FilaPlegable("Notas", o.avisos.orEmpty().first(), Icons.Rounded.Info) {
                o.avisos.orEmpty().forEach { Text(it, color = PaletaMovil.TextoSuave, fontSize = 14.sp) }
            }
        }
    }
    filas += {
        FilaPlegable("¿Cómo se calcula?", "Las fórmulas y por qué puede variar", Icons.Rounded.Calculate) {
            COMO_SE_CALCULA.forEach { Text(it, color = PaletaMovil.TextoSuave, fontSize = 14.sp, lineHeight = 20.sp) }
        }
    }
    Entrada(3) { GrupoPlegable("Detalles", filas) }
    o.descargo?.let { Descargo(it) }
}

/** Tarjeta para ir de a dos en una fila; ocupa toda la altura de la fila. */
@Composable
private fun MiniTarjeta(modifier: Modifier, centrada: Boolean = false, contenido: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxHeight(), shape = RoundedCornerShape(18.dp), color = PaletaMovil.Tarjeta, border = BorderStroke(1.dp, PaletaMovil.Borde)) {
        Column(
            Modifier.padding(16.dp),
            horizontalAlignment = if (centrada) Alignment.CenterHorizontally else Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp, if (centrada) Alignment.CenterVertically else Alignment.Top),
            content = contenido
        )
    }
}

/** Las fórmulas de MetricasCorporales (API), en palabras del socio. */
private val COMO_SE_CALCULA = listOf(
    "Metabolismo basal (Mifflin-St Jeor): 10 × peso en kg + 6.25 × altura en cm − 5 × edad, más 5 en hombres o menos 161 en mujeres.",
    "Gasto diario: el basal por tu actividad, de 1.2 (sedentaria) a 1.9 (muy intensa).",
    "Meta: para bajar de peso, 85 % del gasto; cuerpo atlético, 95 %; ganar músculo, 110 %. " +
        "Nunca se baja del basal ni de 1,500 kcal en hombres o 1,200 en mujeres, y no hay déficit con bajo peso ni antes de los 18.",
    "Macros: proteína de 1.8 a 2 g por kg, un cuarto de las calorías en grasas y el resto en carbohidratos.",
    "Puede variar: son promedios de mucha gente. Tu cuerpo, tu actividad de cada semana y la precisión de las medidas cambian el resultado."
)

/** La estrategia en 2 o 3 palabras, para la tarjeta angosta de la meta. */
internal fun estrategiaCorta(objetivo: String?, mantiene: Boolean = false): String = if (mantiene) "Mantenimiento" else when (objetivo) {
    "BAJAR_PESO" -> "Déficit moderado"
    "GANAR_MUSCULO" -> "Superávit ligero"
    "CUERPO_ATLETICO" -> "Recomposición"
    else -> "Tu meta del día"
}

/** Anillo que se dibuja hasta el % de grasa (escala de 0 a 50 %), con el número contando. */
@Composable
private fun AnilloGrasa(pct: Double, color: Color) {
    var iniciado by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { iniciado = true }
    val avance by animateFloatAsState(if (iniciado) (pct / 50.0).toFloat().coerceIn(0f, 1f) else 0f,
        tween(1100, easing = FastOutSlowInEasing), label = "anillo")
    Box(Modifier.size(112.dp).semantics(mergeDescendants = true) { contentDescription = "Grasa corporal ${numeroCorto(pct)} por ciento" },
        contentAlignment = Alignment.Center) {
        val pista = PaletaMovil.TarjetaOscura
        Canvas(Modifier.fillMaxSize()) {
            val grosor = 10.dp.toPx()
            drawArc(pista, 135f, 270f, false, style = Stroke(grosor, cap = StrokeCap.Round))
            drawArc(color, 135f, 270f * avance, false, style = Stroke(grosor, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                NumeroAnimado(pct.roundToInt(), TextStyle(fontSize = 28.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold))
                Text("%", color = PaletaMovil.TextoSecundario, fontSize = 14.sp, modifier = Modifier.padding(bottom = 4.dp))
            }
            Text("grasa", color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
        }
    }
}

/** Posición del IMC en la escala de la OMS que se dibuja (de 15 a 40). */
internal fun posicionImc(imc: Double): Float = ((imc - 15.0) / 25.0).toFloat().coerceIn(0f, 1f)

/** Escala del IMC por zonas de la OMS; el marcador se desliza hasta tu valor. */
@Composable
private fun EscalaImc(imc: Double, categoria: String) {
    var iniciado by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { iniciado = true }
    val posicion by animateFloatAsState(if (iniciado) posicionImc(imc) else 0f, spring(dampingRatio = 0.7f, stiffness = 60f), label = "imc")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("IMC ${numeroCorto(imc)}", color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            EstadoSuave(categoria, colorImc(categoria))
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(22.dp)) {
            // Zonas: bajo peso < 18,5 · normal < 25 · sobrepeso < 30 · obesidad.
            Row(Modifier.fillMaxWidth().height(8.dp).align(Alignment.Center).clip(RoundedCornerShape(4.dp))) {
                Box(Modifier.weight(3.5f).fillMaxHeight().background(PaletaMovil.Ambar.copy(alpha = 0.55f)))
                Box(Modifier.weight(6.5f).fillMaxHeight().background(PaletaMovil.Verde.copy(alpha = 0.7f)))
                Box(Modifier.weight(5f).fillMaxHeight().background(PaletaMovil.Ambar.copy(alpha = 0.7f)))
                Box(Modifier.weight(10f).fillMaxHeight().background(PaletaMovil.Error.copy(alpha = 0.6f)))
            }
            val marcador = 18.dp
            Box(
                Modifier.offset(x = (maxWidth - marcador) * posicion).size(marcador).align(Alignment.CenterStart)
                    .clip(CircleShape).background(PaletaMovil.Texto).border(3.dp, PaletaMovil.Fondo, CircleShape)
            )
        }
        Row(Modifier.fillMaxWidth()) {
            Text("Bajo", color = PaletaMovil.TextoSecundario, fontSize = 11.sp, modifier = Modifier.weight(3.5f))
            Text("Normal", color = PaletaMovil.TextoSecundario, fontSize = 11.sp, modifier = Modifier.weight(6.5f))
            Text("Sobrepeso", color = PaletaMovil.TextoSecundario, fontSize = 11.sp, modifier = Modifier.weight(5f))
            Text("Obesidad", color = PaletaMovil.TextoSecundario, fontSize = 11.sp, modifier = Modifier.weight(10f))
        }
    }
}

/** Estado de la rutina con color e ícono (nunca solo color). */
@Composable
internal fun EstadoRutina(asignada: Boolean, conEntrenador: Boolean, conFoto: Boolean = true) {
    val color = if (asignada) PaletaMovil.Verde else PaletaMovil.Ambar
    Surface(shape = RoundedCornerShape(14.dp), color = PaletaMovil.Fondo.copy(alpha = 0.55f)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (asignada) Icons.Rounded.CheckCircle else Icons.Rounded.HourglassTop, null, tint = color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text(if (asignada) "Rutina lista" else "Esperando tu rutina", color = color, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(
                    when {
                        asignada -> "Ya tienes una para este objetivo."
                        conEntrenador -> if (conFoto) "Tu entrenador ya ve tus datos, no tu foto." else "Tu entrenador ya ve tus datos."
                        else -> if (conFoto) "Tus datos quedaron guardados; tu foto, no." else "Tus datos quedaron guardados."
                    },
                    color = PaletaMovil.TextoSuave, fontSize = 13.sp
                )
            }
        }
    }
}

/** Qué hace la meta por el objetivo, en una frase. */
internal fun estrategiaDe(objetivo: String?): String = when (objetivo) {
    "BAJAR_PESO" -> "Un déficit moderado para perder grasa sin perder músculo."
    "GANAR_MUSCULO" -> "Un pequeño extra para construir músculo con la menor grasa."
    "CUERPO_ATLETICO" -> "Casi tu gasto, con proteína alta, para definir y rendir."
    else -> "Tu meta de calorías para el día."
}

/** Cómo está un indicador; el color sale de la paleta del modo (claro u oscuro). */
internal enum class NivelSalud { BIEN, ATENCION, ALTO, NEUTRO }

internal fun nivelImc(categoria: String): NivelSalud = when {
    categoria.startsWith("Peso normal") -> NivelSalud.BIEN
    categoria.startsWith("Obesidad") -> NivelSalud.ALTO
    categoria.startsWith("No aplica") -> NivelSalud.NEUTRO
    else -> NivelSalud.ATENCION
}

internal fun nivelGrasa(categoria: String): NivelSalud = when (categoria) {
    "Atlético", "En forma" -> NivelSalud.BIEN
    "Elevado" -> NivelSalud.ALTO
    else -> NivelSalud.ATENCION
}

@Composable @ReadOnlyComposable
internal fun colorNivel(nivel: NivelSalud): Color = when (nivel) {
    NivelSalud.BIEN -> PaletaMovil.Verde
    NivelSalud.ALTO -> PaletaMovil.Error
    NivelSalud.ATENCION -> PaletaMovil.Ambar
    NivelSalud.NEUTRO -> PaletaMovil.TextoSecundario
}

@Composable @ReadOnlyComposable
internal fun colorImc(categoria: String): Color = colorNivel(nivelImc(categoria))

@Composable @ReadOnlyComposable
internal fun colorGrasa(categoria: String): Color = colorNivel(nivelGrasa(categoria))
