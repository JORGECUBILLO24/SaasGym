package com.saasgym.app.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import java.util.Locale
import kotlin.math.roundToLong
import android.app.Activity
import android.os.Build
import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.saasgym.app.datos.Cuenta
import com.saasgym.app.datos.DatosEntrenamiento
import com.saasgym.app.datos.SerieLocal
import com.saasgym.app.datos.SubidaPendientes
import com.saasgym.app.datos.TrabajoSubida
import com.saasgym.app.entrenamiento.Descanso
import com.saasgym.app.entrenamiento.EstadoSubida
import com.saasgym.app.entrenamiento.FilaSerie
import com.saasgym.app.entrenamiento.Marca
import com.saasgym.app.entrenamiento.Unidad
import com.saasgym.app.entrenamiento.VistaEjercicio
import com.saasgym.app.entrenamiento.anotaSeries
import com.saasgym.app.entrenamiento.estadoSubida
import com.saasgym.app.entrenamiento.etiquetaPeso
import com.saasgym.app.entrenamiento.marcaHablada
import com.saasgym.app.entrenamiento.nombreDia
import com.saasgym.app.entrenamiento.primerPendiente
import com.saasgym.app.entrenamiento.propuesta
import com.saasgym.app.entrenamiento.textoEstadoSubida
import com.saasgym.app.entrenamiento.textoMarca
import com.saasgym.app.entrenamiento.textoPropuesta
import com.saasgym.app.entrenamiento.textoQueSigue
import com.saasgym.app.entrenamiento.tiempoDescanso
import com.saasgym.app.network.EjercicioRutinaResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SessionStore
import com.saasgym.app.ui.theme.FuenteTitulo
import com.saasgym.app.viewmodel.EntrenarViewModel
import kotlinx.coroutines.delay

private const val QUINCE_MINUTOS = 15 * 60_000L
private const val PARA_DESHACER = 5_000L

/**
 * La pantalla de entrenamiento: un ejercicio a la vez, con sus series arriba y los controles abajo, al
 * alcance del pulgar. Funciona con lo guardado en el celular: no espera a la API ni necesita sesión.
 */
@Composable
internal fun PantallaEntrenar(
    cuenta: Cuenta,
    rutinaId: String,
    onSalir: () -> Unit,
    vm: EntrenarViewModel = viewModel(),
    reloj: () -> Long = SystemClock::elapsedRealtime
) {
    val context = LocalContext.current
    val ciclo = LocalLifecycleOwner.current
    var intento by remember { mutableIntStateOf(0) }
    LaunchedEffect(cuenta, rutinaId, intento) {
        ciclo.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { vm.observar(cuenta, rutinaId) }
    }
    LaunchedEffect(cuenta) { vm.actualizarResumen(cuenta) }
    DisposableEffect(Unit) {
        onDispose { if ((context as? Activity)?.isChangingConfigurations != true) vm.alSalir() }
    }
    // Atrás sale sin terminar: la sesión sigue abierta y se retoma al volver.
    BackHandler(onBack = onSalir)

    val datos = vm.datos
    val ejercicios = remember(vm.plan) { vm.plan?.ejercicios.orEmpty().filter { it.ejercicioId != null }.distinctBy { it.ejercicioId } }
    // Al terminar se ve lo que se hizo antes de salir.
    var resumen by remember { mutableStateOf<ResumenFinal?>(null) }
    // Sin contar el teclado: solo se abre sobre un diálogo, y achicar la pantalla movería los controles que lo abrieron.
    val sinTeclado = WindowInsets.systemBars.union(WindowInsets.displayCutout)
    Box(Modifier.fillMaxSize().background(PaletaMovil.Fondo).pantallaEncendida(vm.deshacer).windowInsetsPadding(sinTeclado), contentAlignment = Alignment.TopCenter) {
        val terminado = resumen
        when {
            terminado != null -> ResumenDelEntrenamiento(terminado, datos?.unidad ?: Unidad.KG, onSalir)
            vm.falloAlLeer -> AvisoCompleto("No se pudo leer lo guardado en el celular", "Tus series siguen ahí. Prueba de nuevo.", onSalir) { intento++ }
            datos == null -> PantallaCargando("Abriendo tu rutina…")
            // Con la rutina en el celular pero sin nada para hoy: se dice, y cuál sigue.
            ejercicios.isEmpty() && datos.sigue != null -> datos.sigue.let { sigue ->
                AvisoCompleto(
                    "Hoy, ${nombreDia(datos.dia).lowercase()}, no te toca entrenar",
                    textoQueSigue(sigue) + sigue.ejercicios.mapNotNull { it.ejercicio }.joinToString("") { "\n· $it" }, onSalir
                )
            }
            ejercicios.isEmpty() -> AvisoCompleto("Esta rutina ya no está en tu celular", "Vuelve a tus rutinas y elige otra.", onSalir)
            else -> Entrenamiento(vm, datos, ejercicios, reloj, onSalir) { resumen = it }
        }
    }
    if (vm.falloAlGuardar) AlertDialog(
        onDismissRequest = vm::olvidarFallo,
        title = { Text("No se guardó", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
        text = { Text("No se pudo guardar en el celular. Revisa que tenga espacio e inténtalo de nuevo.", color = PaletaMovil.TextoSecundario) },
        confirmButton = { TextButton(onClick = vm::olvidarFallo) { Text("Entendido", fontWeight = FontWeight.Bold) } },
        containerColor = PaletaMovil.Tarjeta
    )
}

/** Mientras se vea la pantalla y se use: a los 15 minutos sin tocar nada se deja apagar. [uso] cuenta como un toque. */
@Composable
private fun Modifier.pantallaEncendida(uso: Any?): Modifier {
    val vista = LocalView.current
    var toques by remember { mutableIntStateOf(0) }
    LaunchedEffect(toques, uso) {
        vista.keepScreenOn = true
        delay(QUINCE_MINUTOS)
        vista.keepScreenOn = false
    }
    DisposableEffect(vista) { onDispose { vista.keepScreenOn = false } }
    return pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            toques++
        }
    }
}

@Composable
private fun AvisoCompleto(titulo: String, detalle: String, onSalir: () -> Unit, onReintentar: (() -> Unit)? = null) {
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(20.dp)) {
        BotonVolver(onSalir)
        Spacer(Modifier.height(16.dp))
        EstadoVacio(titulo, detalle)
        if (onReintentar != null) TextButton(onClick = onReintentar, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reintentar", fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun Entrenamiento(
    vm: EntrenarViewModel, datos: DatosEntrenamiento, ejercicios: List<EjercicioRutinaResponse>, reloj: () -> Long, onSalir: () -> Unit,
    onTerminado: (ResumenFinal) -> Unit
) {
    val context = LocalContext.current
    val vista = LocalView.current
    val ciclo = LocalLifecycleOwner.current

    // Se fija al abrir: si se recalculara, completar un ejercicio sacaría al socio de él.
    var elegido by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(ejercicios, elegido) {
        if (ejercicios.none { it.ejercicioId == elegido }) elegido = primerPendiente(ejercicios, datos.hechos)
    }
    val indice = ejercicios.indexOfFirst { it.ejercicioId == elegido }
    val ejercicio = ejercicios.getOrNull(indice) ?: return
    val id = ejercicio.ejercicioId ?: return
    val series = vm.vista(id) ?: return
    val unidad = datos.unidad ?: Unidad.KG

    var viendoLista by remember { mutableStateOf(false) }
    var viendoDemostracion by remember { mutableStateOf(false) }
    var terminando by remember { mutableStateOf(false) }
    var corrigiendo by rememberSaveable { mutableStateOf<String?>(null) }

    /** Lo que lee TalkBack cuando pasa algo; no se ve. */
    var anuncio by remember { mutableStateOf("") }
    var finDescanso by rememberSaveable { mutableLongStateOf(0L) }
    var duracionDescanso by rememberSaveable { mutableIntStateOf(0) }
    var ahora by remember { mutableLongStateOf(reloj()) }
    LaunchedEffect(finDescanso) {
        if (finDescanso == 0L) return@LaunchedEffect
        val descanso = Descanso(finDescanso)
        ciclo.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            var antes: Long? = null // al volver a la app no se avisa: solo se ve que terminó
            while (true) {
                ahora = reloj()
                if (descanso.terminoEntre(antes, ahora)) {
                    anuncio = "Terminó el descanso."
                    repeat(3) { vista.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS); delay(250) }
                }
                if (descanso.termino(ahora)) break
                antes = ahora
                delay(200)
            }
        }
    }

    // Puede vencer sin que ningún pedido lo note: se mira al abrir y cada vez que algo cambia.
    val rechazada by RetrofitClient.sesionExpirada.collectAsState()
    val vencida = remember(datos, rechazada) { SessionStore.cargar(context) == null }
    val subidas = remember(context) { SubidaPendientes.observar(context) }
    val trabajo by subidas.collectAsState(TrabajoSubida())

    val tiempo = LocalAccessibilityManager.current
    LaunchedEffect(vm.deshacer) {
        val ultimo = vm.deshacer ?: return@LaunchedEffect
        // Quien usa TalkBack u otra ayuda puede haber pedido más tiempo para los avisos.
        delay(tiempo?.calculateRecommendedTimeoutMillis(PARA_DESHACER, containsText = true, containsControls = true) ?: PARA_DESHACER)
        vm.olvidarDeshacer(ultimo)
    }

    fun guardar(fila: FilaSerie, marca: Marca) = vm.guardar(id, fila.numero, marca) {
        vista.vibrarAlGuardar()
        val inicio = reloj()
        ahora = inicio
        val descanso = Descanso.empezar(ejercicio.tiempoDescansoSegundos, inicio)
        finDescanso = descanso?.fin ?: 0L
        duracionDescanso = descanso?.quedan(inicio) ?: 0
        anuncio = "Serie ${fila.numero} guardada, ${marcaHablada(marca, unidad)}." +
            descanso?.let { " Descanso de ${it.quedan(inicio)} segundos." }.orEmpty()
    }

    fun terminar() {
        val hecho = resumenDe(datos, ejercicios, System.currentTimeMillis())
        vm.terminar { finDescanso = 0L; elegido = null; if (hecho.ejercicios > 0) onTerminado(hecho) else onSalir() }
    }

    val siguiente = (ejercicios.drop(indice + 1) + ejercicios.take(indice)).firstOrNull { it.ejercicioId !in datos.hechos }

    val reducir = movimientoReducido()
    val paginas = rememberPagerState(initialPage = indice) { ejercicios.size }
    var deslizado by remember { mutableStateOf(false) }
    val lista by rememberUpdatedState(ejercicios)
    LaunchedEffect(indice) {
        if (paginas.currentPage != indice) { if (reducir) paginas.scrollToPage(indice) else paginas.animateScrollToPage(indice) }
    }
    LaunchedEffect(paginas) { paginas.interactionSource.interactions.collect { if (it is DragInteraction.Start) deslizado = true } }
    LaunchedEffect(paginas) {
        snapshotFlow { paginas.settledPage }.collect { pagina ->
            if (deslizado) { deslizado = false; lista.getOrNull(pagina)?.ejercicioId?.let { elegido = it } }
        }
    }
    // El botón grande ya termina cuando no queda nada: ahí sobra el menú.
    val botonTermina = siguiente == null && (if (ejercicio.anotaSeries) series.actual == null else id in datos.hechos)

    BoxWithConstraints(Modifier.widthIn(max = 640.dp).fillMaxSize()) {
        // Con poca altura o letra muy grande los controles van con el resto: fijos taparían las series.
        val letraGrande = LocalDensity.current.fontScale >= 1.5f
        val controlesFijos = maxHeight >= 560.dp && !letraGrande
        val deshacer: @Composable (Modifier) -> Unit = { modifier ->
            vm.deshacer?.let { ultimo ->
                BarraDeshacer(ultimo.texto, modifier) {
                    vm.deshacer()
                    if (!ultimo.eraBorrado) finDescanso = 0L
                    anuncio = if (ultimo.eraBorrado) "Serie ${ultimo.fila} recuperada." else "Serie ${ultimo.fila} quitada."
                }
            }
        }
        val controles: @Composable () -> Unit = {
            val fila = series.actual
            if (ejercicio.anotaSeries && fila != null) {
                ControlesSerie(fila.propuesta, unidad, etiquetaPeso(ejercicio.equipo)) { vm.cambiar(id, fila.numero, it) }
            }
        }
        Column(Modifier.fillMaxSize()) {
            Cabecera(ejercicio, nombreDia(datos.dia), indice, ejercicios.size, puedeTerminar = datos.sesionId != null && !botonTermina, onSalir, { viendoLista = true }) { terminando = true }
            val completados = ejercicios.count { it.ejercicioId in datos.hechos }
            BarraAvance(
                completados.toFloat() / ejercicios.size, PaletaMovil.Verde, Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                descripcion = "$completados de ${ejercicios.size} ejercicios completados"
            )
            HorizontalPager(
                state = paginas, modifier = Modifier.weight(1f).fillMaxWidth().testTag("ejercicios"),
                key = { ejercicios.getOrNull(it)?.ejercicioId ?: -1L - it }, verticalAlignment = Alignment.Top
            ) { pagina ->
                val este = ejercicios.getOrNull(pagina) ?: return@HorizontalPager
                val suId = este.ejercicioId ?: return@HorizontalPager
                val susSeries = vm.vista(suId) ?: return@HorizontalPager
                Column(
                    // Desde arriba en cada ejercicio.
                    Modifier.fillMaxSize().verticalScroll(remember(suId) { androidx.compose.foundation.ScrollState(0) }).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (vencida) Aviso("Tu sesión venció. Tus series quedan en este celular; inicia sesión al terminar.", PaletaMovil.Ambar)
                    Navegacion(este, ejercicios.getOrNull(pagina - 1), ejercicios.getOrNull(pagina + 1), { elegido = it }) { viendoDemostracion = true }
                    if (este.anotaSeries) {
                        Referencias(susSeries, unidad)
                        ListaDeSeries(susSeries, datos, suId, unidad, activa = pagina == paginas.settledPage, onUnidad = vm::elegirUnidad, onCorregir = { corrigiendo = it.id }) { vm.agregarSerie(suId) }
                    } else DatosDelEjercicio(este)
                    if (!controlesFijos && suId == id) controles()
                    Subida(datos, trabajo, puedeReintentar = !vencida, vm::reintentarSubida)
                    Spacer(Modifier.height(12.dp))
                }
            }
            HorizontalDivider(color = PaletaMovil.Borde)
            Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // «Deshacer» va aquí, con su lugar: encima de la lista tapaba «Agregar serie».
                // Sin lugar para los dos, unos segundos se ve solo «Deshacer»; el descanso sigue corriendo.
                if (vm.deshacer != null) deshacer(Modifier)
                if (finDescanso != 0L && (controlesFijos || vm.deshacer == null)) BarraDescanso(
                    Descanso(finDescanso).quedan(ahora), duracionDescanso, letraGrande,
                    onMover = { segundos ->
                        ahora = reloj()
                        finDescanso = Descanso(finDescanso).mover(segundos, ahora).fin
                        duracionDescanso = maxOf(duracionDescanso, Descanso(finDescanso).quedan(ahora))
                    }
                ) { finDescanso = 0L }
                if (controlesFijos) controles()
                BotonPrincipal(
                    ejercicio, series.actual, hecho = id in datos.hechos, siguiente,
                    onGuardar = ::guardar, onMarcar = { vm.marcar(id, it) }, onSiguiente = { elegido = it }, onTerminar = { terminando = true }
                )
            }
        }
        Box(Modifier.size(1.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = anuncio })
    }

    if (datos.unidad == null) PreguntaUnidad(onSalir, vm::elegirUnidad)
    if (viendoLista) ListaDeEjercicios(vm, ejercicios, datos.hechos, id, { viendoLista = false }) { viendoLista = false; elegido = it }
    if (viendoDemostracion) DemostracionEjercicio(
        nombre = ejercicio.ejercicio.orEmpty(), gifUrl = ejercicio.gifUrl, datos = ejercicio.datosVisibles(), instrucciones = ejercicio.instrucciones.orEmpty()
    ) { viendoDemostracion = false }
    datos.series.filter { it.ejercicioId == id }.withIndex().firstOrNull { it.value.id == corrigiendo }?.let { (i, serie) ->
        CorregirSerie(serie, i + 1, unidad, etiquetaPeso(ejercicio.equipo), { corrigiendo = null }, { corrigiendo = null; vm.corregir(serie, it) }) {
            corrigiendo = null
            vm.borrar(serie, i + 1)
            anuncio = "Serie ${i + 1} borrada."
        }
    }
    if (terminando) AlertDialog(
        onDismissRequest = { terminando = false },
        title = { Text("¿Terminar el entrenamiento?", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
        text = {
            val hechas = datos.series.size
            Text(
                "Hiciste ${if (hechas == 1) "1 serie" else "$hechas series"}. Lo que anotes después de terminar cuenta como otro entrenamiento.",
                color = PaletaMovil.TextoSecundario
            )
        },
        confirmButton = { TextButton(onClick = { terminando = false; terminar() }) { Text("Sí, terminar", fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = { terminando = false }) { Text("Seguir entrenando", color = PaletaMovil.TextoSecundario) } },
        containerColor = PaletaMovil.Tarjeta
    )
}

/** Sin permiso de vibración: es la respuesta al toque del sistema y respeta el ajuste del teléfono. */
private fun View.vibrarAlGuardar() {
    performHapticFeedback(if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.LONG_PRESS)
}

private fun EjercicioRutinaResponse.datosVisibles() =
    datosEjercicio(tipoEjercicio, series, repeticiones, pesoSugeridoKg, duracionSegundos, tiempoDescansoSegundos)

@Composable
private fun Cabecera(
    ejercicio: EjercicioRutinaResponse, dia: String, indice: Int, total: Int, puedeTerminar: Boolean, onSalir: () -> Unit, onLista: () -> Unit, onTerminar: () -> Unit
) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onSalir, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Salir sin terminar", tint = PaletaMovil.Texto)
        }
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp))
                .clickable(onClickLabel = "Ver todos los ejercicios", onClick = onLista).padding(horizontal = 8.dp, vertical = 4.dp)
        ) {
            Text(
                ejercicio.ejercicio ?: "Ejercicio ${indice + 1}", color = PaletaMovil.Texto, fontSize = 22.sp, lineHeight = 24.sp,
                fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            Text("$dia · ${indice + 1} de $total · Ver todos", color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
        }
        if (puedeTerminar) Box {
            var abierto by remember { mutableStateOf(false) }
            IconButton(onClick = { abierto = true }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Rounded.MoreVert, contentDescription = "Más opciones", tint = PaletaMovil.Texto)
            }
            DropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }, containerColor = PaletaMovil.Tarjeta) {
                DropdownMenuItem(text = { Text("Terminar antes", color = PaletaMovil.Texto) }, onClick = { abierto = false; onTerminar() })
            }
        }
    }
}

@Composable
private fun Navegacion(
    actual: EjercicioRutinaResponse, anterior: EjercicioRutinaResponse?, siguiente: EjercicioRutinaResponse?, onIr: (Long?) -> Unit, onDemostracion: () -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconButton(onClick = { onIr(anterior?.ejercicioId) }, enabled = anterior != null, modifier = Modifier.size(48.dp)) {
            Icon(
                Icons.Rounded.ChevronLeft, tint = if (anterior != null) PaletaMovil.Texto else PaletaMovil.Borde,
                contentDescription = anterior?.let { "Ejercicio anterior: ${it.ejercicio}" }
            )
        }
        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
            MiniaturaDemostracion(actual.ejercicio.orEmpty(), actual.gifUrl, onDemostracion)
        }
        IconButton(onClick = { onIr(siguiente?.ejercicioId) }, enabled = siguiente != null, modifier = Modifier.size(48.dp)) {
            Icon(
                Icons.Rounded.ChevronRight, tint = if (siguiente != null) PaletaMovil.Texto else PaletaMovil.Borde,
                contentDescription = siguiente?.let { "Ejercicio siguiente: ${it.ejercicio}" }
            )
        }
    }
}

@Composable
private fun Referencias(series: VistaEjercicio, unidad: Unidad) {
    series.vezPasada?.let { Text("La vez pasada: ${textoMarca(it, unidad)}", color = PaletaMovil.TextoSuave, fontSize = 15.sp) }
    series.sugerida?.let { Text("Tu entrenador sugiere: ${textoPropuesta(it, unidad)}", color = PaletaMovil.TextoSuave, fontSize = 15.sp) }
}

@Composable
private fun ListaDeSeries(
    series: VistaEjercicio, datos: DatosEntrenamiento, ejercicioId: Long, unidad: Unidad, activa: Boolean,
    onUnidad: (Unidad) -> Unit, onCorregir: (SerieLocal) -> Unit, onAgregar: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Series", color = PaletaMovil.TextoSecundario, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        SelectorUnidad(unidad, onUnidad)
    }
    series.filas.forEach { fila ->
        FilaDeSerie(fila, esAhora = fila.numero == series.actual?.numero, unidad, activa) { fila.serie?.let(onCorregir) }
    }
    datos.borradasEnOtro.filter { it.ejercicioId == ejercicioId }.forEach {
        Text("La serie de ${textoMarca(it.marca, unidad)} se borró en otro celular.", color = PaletaMovil.Ambar, fontSize = 13.sp)
    }
    TextButton(onClick = onAgregar, modifier = Modifier.heightIn(min = 48.dp)) { Text("+ Agregar serie", color = PaletaMovil.TextoSuave, fontWeight = FontWeight.Bold) }
}

@Composable
private fun FilaDeSerie(fila: FilaSerie, esAhora: Boolean, unidad: Unidad, activa: Boolean, onTocar: () -> Unit) {
    val serie = fila.serie
    // Al pasar de serie, la que toca queda a la vista.
    val aLaVista = remember { BringIntoViewRequester() }
    // Solo en la página que se ve: en la vecina movería el deslizamiento.
    LaunchedEffect(esAhora, activa) { if (esAhora && activa) aLaVista.bringIntoView() }
    val reducir = movimientoReducido()
    val lleno by animateFloatAsState(if (serie != null) 1f else 0f, tween(if (reducir) 0 else 350), label = "serie")
    val borde by animateColorAsState(
        if (esAhora) MaterialTheme.colorScheme.primary.copy(alpha = 0.7f) else Color.Transparent, tween(if (reducir) 0 else 300), label = "foco"
    )
    val verde = PaletaMovil.VerdeFondo
    val texto = textoPropuesta(fila.propuesta, unidad)
    val hablado = when {
        serie != null -> "Serie ${fila.numero}, ${marcaHablada(serie.marca, unidad)}, guardada"
        else -> "Serie ${fila.numero}, $texto, ${if (esAhora) "ahora" else "pendiente"}"
    }
    Column(
        Modifier.fillMaxWidth().bringIntoViewRequester(aLaVista).clip(RoundedCornerShape(12.dp))
            .background(if (esAhora) PaletaMovil.Campo else PaletaMovil.Fondo)
            .drawBehind { if (lleno > 0f) drawRect(verde, size = Size(size.width * lleno, size.height)) }
            .border(1.5.dp, borde, RoundedCornerShape(12.dp))
            .then(if (serie != null) Modifier.clickable(onClickLabel = "Corregir o borrar", onClick = onTocar) else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = listOfNotNull(hablado, serie?.motivo).joinToString(". ") }
            .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Row(Modifier.clearAndSetSemantics {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("${fila.numero}", color = PaletaMovil.TextoSecundario, fontSize = 15.sp)
            Text(
                texto, color = if (serie != null || esAhora) PaletaMovil.Texto else PaletaMovil.TextoSecundario, fontSize = 17.sp,
                fontWeight = if (esAhora) FontWeight.Bold else FontWeight.Medium, modifier = Modifier.weight(1f)
            )
            AnimatedVisibility(serie != null, enter = if (reducir) EnterTransition.None else scaleIn(tween(250)) + fadeIn(tween(250)), exit = ExitTransition.None) {
                Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = PaletaMovil.Verde)
            }
            if (serie == null && esAhora) Text("← ahora", color = PaletaMovil.TextoSuave, fontSize = 13.sp)
        }
        serie?.motivo?.let { Text(it, color = PaletaMovil.Error, fontSize = 13.sp, modifier = Modifier.clearAndSetSemantics {}) }
    }
}

/** Cardio, movilidad y estiramiento: lo que pidió el entrenador, sin series que anotar. */
@Composable
private fun DatosDelEjercicio(ejercicio: EjercicioRutinaResponse) {
    val datos = ejercicio.datosVisibles() + listOfNotNull(
        ejercicio.distanciaMetros?.let { DatoEjercicio("${it.sinCeros()} m", "distancia") },
        ejercicio.velocidadNivel?.let { DatoEjercicio(it.sinCeros(), "velocidad o nivel") },
        ejercicio.inclinacion?.let { DatoEjercicio("${it.sinCeros()}%", "inclinación") }
    )
    if (datos.isEmpty()) Text("Hazlo como te indicó tu entrenador y márcalo al terminar.", color = PaletaMovil.TextoSuave, fontSize = 15.sp)
    datos.forEach { dato ->
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaletaMovil.Campo).semantics(mergeDescendants = true) {}.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(dato.etiqueta.replaceFirstChar { it.uppercase() }, color = PaletaMovil.TextoSecundario, fontSize = 15.sp, modifier = Modifier.weight(1f))
            Text(dato.valor, color = PaletaMovil.Texto, fontSize = 24.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
        }
    }
}

private fun Double.sinCeros() = if (this % 1.0 == 0.0) toLong().toString() else toString()

@Composable
private fun Subida(datos: DatosEntrenamiento, trabajo: TrabajoSubida, puedeReintentar: Boolean, onReintentar: () -> Unit) {
    val estado = estadoSubida(datos.porSubir, datos.detenidas, trabajo.corriendo, trabajo.fallo)
    if (estado == EstadoSubida.TODO_SUBIDO && datos.series.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            textoEstadoSubida(estado, datos.porSubir + datos.detenidas), fontSize = 13.sp, modifier = Modifier.weight(1f),
            color = if (estado == EstadoSubida.FALLO) PaletaMovil.Error else PaletaMovil.TextoSecundario
        )
        if (estado == EstadoSubida.FALLO && puedeReintentar) TextButton(onClick = onReintentar, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Reintentar", color = PaletaMovil.TextoSuave, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun Aviso(texto: String, color: androidx.compose.ui.graphics.Color) {
    Text(
        texto, color = color, fontSize = 14.sp, lineHeight = 19.sp,
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaletaMovil.Campo).padding(14.dp)
    )
}

@Composable
private fun BarraDeshacer(texto: String, modifier: Modifier, onDeshacer: () -> Unit) {
    Surface(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), color = PaletaMovil.Tarjeta, border = BorderStroke(1.dp, PaletaMovil.Borde)
    ) {
        Row(Modifier.padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(texto, color = PaletaMovil.Texto, fontSize = 14.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = onDeshacer, modifier = Modifier.heightIn(min = 48.dp)) { Text("Deshacer", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black) }
        }
    }
}

@Composable
private fun BarraDescanso(quedan: Int, total: Int, enDosLineas: Boolean, onMover: (Int) -> Unit, onCerrar: () -> Unit) {
    // Se anuncia al empezar y al terminar, no cada segundo.
    val texto: @Composable (Modifier) -> Unit = {
        Text(
            if (quedan == 0) "Descanso terminado" else "Descanso ${tiempoDescanso(quedan)}",
            color = PaletaMovil.Texto, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = it
        )
    }
    BarraAvance(
        if (quedan == 0) 1f else quedan.toFloat() / maxOf(total, 1),
        if (quedan == 0) PaletaMovil.Verde else MaterialTheme.colorScheme.primary, alEntrar = false
    )
    if (enDosLineas) texto(Modifier)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!enDosLineas) texto(Modifier.weight(1f))
        if (quedan > 0) listOf(-15, 15).forEach { segundos ->
            TextButton(onClick = { onMover(segundos) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(
                    if (segundos < 0) "−15 s" else "+15 s", color = PaletaMovil.TextoSuave,
                    modifier = Modifier.clearAndSetSemantics { contentDescription = if (segundos < 0) "Quitar 15 segundos al descanso" else "Sumar 15 segundos al descanso" }
                )
            }
        }
        TextButton(onClick = onCerrar, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(if (quedan == 0) "Listo" else "Saltar", color = PaletaMovil.TextoSuave, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BotonPrincipal(
    ejercicio: EjercicioRutinaResponse, fila: FilaSerie?, hecho: Boolean, siguiente: EjercicioRutinaResponse?,
    onGuardar: (FilaSerie, Marca) -> Unit, onMarcar: (Boolean) -> Unit, onSiguiente: (Long?) -> Unit, onTerminar: () -> Unit
) {
    val ancho = Modifier.fillMaxWidth()
    if (!ejercicio.anotaSeries) {
        BotonCompletado(hecho, { onMarcar(!hecho) }, ancho)
        if (!hecho) return
    } else if (fila != null) {
        val marca = fila.propuesta.completa()
        Button(
            onClick = { marca?.let { onGuardar(fila, it) } }, enabled = marca != null, shape = RoundedCornerShape(16.dp), modifier = ancho.heightIn(min = 64.dp),
            // Dice qué falta: tiene que poder leerse.
            colors = ButtonDefaults.buttonColors(disabledContainerColor = PaletaMovil.Campo, disabledContentColor = PaletaMovil.TextoSuave)
        ) {
            Text(
                when {
                    marca != null -> "GUARDAR SERIE ${fila.numero}"
                    fila.propuesta.pesoCentesimas == null -> "Pon el peso para guardar"
                    else -> "Pon las repeticiones para guardar"
                },
                fontSize = 18.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center
            )
        }
        return
    }
    Button(
        onClick = { if (siguiente != null) onSiguiente(siguiente.ejercicioId) else onTerminar() },
        shape = RoundedCornerShape(16.dp), modifier = ancho.heightIn(min = 64.dp)
    ) {
        Text(
            if (siguiente != null) "Siguiente: ${siguiente.ejercicio}" else "Terminar entrenamiento",
            fontSize = 17.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PreguntaUnidad(onSalir: () -> Unit, onElegir: (Unidad) -> Unit) = AlertDialog(
    onDismissRequest = onSalir, // atrás: salir de la pantalla, no elegir por el socio
    properties = DialogProperties(dismissOnClickOutside = false),
    title = { Text("¿Usas kilos o libras?", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
    text = { Text("Así verás los pesos. Puedes cambiarlo después en esta misma pantalla.", color = PaletaMovil.TextoSecundario) },
    confirmButton = {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Unidad.KG to "Kilos (kg)", Unidad.LB to "Libras (lb)").forEach { (unidad, texto) ->
                Button(onClick = { onElegir(unidad) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = RoundedCornerShape(12.dp)) {
                    Text(texto, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    },
    containerColor = PaletaMovil.Tarjeta
)

@Composable
private fun ListaDeEjercicios(
    vm: EntrenarViewModel, ejercicios: List<EjercicioRutinaResponse>, hechos: Set<Long>, actual: Long, onCerrar: () -> Unit, onElegir: (Long?) -> Unit
) = AlertDialog(
    onDismissRequest = onCerrar,
    title = { Text("Hazlos en el orden que quieras", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ejercicios.forEach { ejercicio ->
                val filas = ejercicio.ejercicioId?.let(vm::vista)?.filas.orEmpty()
                val estado = listOfNotNull(
                    if (ejercicio.ejercicioId in hechos) "Completado" else null,
                    if (ejercicio.anotaSeries) "${filas.count { it.serie != null }} de ${filas.size} series" else null
                ).joinToString(" · ").ifEmpty { "Pendiente" }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(if (ejercicio.ejercicioId == actual) PaletaMovil.Borde else PaletaMovil.Campo)
                        .clickable { onElegir(ejercicio.ejercicioId) }.heightIn(min = 56.dp).padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(ejercicio.ejercicio.orEmpty(), color = PaletaMovil.Texto, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        Text(estado, color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
                    }
                    if (ejercicio.ejercicioId in hechos) Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = PaletaMovil.Verde)
                }
            }
        }
    },
    confirmButton = { TextButton(onClick = onCerrar) { Text("Cerrar", color = PaletaMovil.TextoSuave) } },
    containerColor = PaletaMovil.Tarjeta
)

@Composable
private fun CorregirSerie(
    serie: SerieLocal, numero: Int, unidad: Unidad, etiquetaPeso: String, onCerrar: () -> Unit, onGuardar: (Marca) -> Unit, onBorrar: () -> Unit
) {
    var propuesta by remember(serie.id) { mutableStateOf(serie.marca.propuesta()) }
    val marca = propuesta.completa()
    AlertDialog(
        onDismissRequest = onCerrar,
        title = { Text("Corregir la serie $numero", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                serie.motivo?.let { Text(it, color = PaletaMovil.Error) }
                ControlesSerie(propuesta, unidad, etiquetaPeso, de = " de la serie $numero") { propuesta = it }
            }
        },
        confirmButton = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val ancho = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                Button(onClick = { marca?.let(onGuardar) }, enabled = marca != null, modifier = ancho, shape = RoundedCornerShape(12.dp)) { Text("Guardar cambios", fontWeight = FontWeight.Bold) }
                TextButton(onClick = onBorrar, modifier = ancho) { Text("Borrar serie", color = PaletaMovil.Error) }
                TextButton(onClick = onCerrar, modifier = ancho) { Text("Cancelar", color = PaletaMovil.TextoSecundario) }
            }
        },
        containerColor = PaletaMovil.Tarjeta
    )
}

private data class ResumenFinal(val ejercicios: Int, val series: Int, val pesoCentesimas: Long, val minutos: Long?)

private fun resumenDe(datos: DatosEntrenamiento, ejercicios: List<EjercicioRutinaResponse>, ahora: Long): ResumenFinal {
    val conSeries = datos.series.map { it.ejercicioId }
    val marcados = ejercicios.filter { !it.anotaSeries && it.ejercicioId in datos.hechos }.mapNotNull { it.ejercicioId }
    return ResumenFinal(
        ejercicios = (conSeries + marcados).distinct().size,
        series = datos.series.size,
        pesoCentesimas = datos.series.sumOf { it.pesoCentesimas.toLong() * it.repeticiones },
        minutos = datos.series.minOfOrNull { it.realizadaEn }?.let { ((ahora - it) / 60_000).coerceAtLeast(1) }
    )
}

/** Lo que se hizo, con una celebración corta que no se repite. */
@Composable
private fun ResumenDelEntrenamiento(resumen: ResumenFinal, unidad: Unidad, onListo: () -> Unit) {
    val reducir = movimientoReducido()
    val celebracion = remember { Animatable(if (reducir) 1f else 0f) }
    LaunchedEffect(Unit) { celebracion.animateTo(1f, tween(700)) }
    val verde = PaletaMovil.Verde
    Column(
        Modifier.widthIn(max = 640.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Box(
            Modifier.size(140.dp).drawBehind {
                // Un aro que se abre y se apaga.
                val avance = celebracion.value
                drawCircle(verde.copy(alpha = 1f - avance), radius = size.minDimension / 2 * avance, style = Stroke(6.dp.toPx()))
            },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.CheckCircle, contentDescription = null, tint = verde,
                modifier = Modifier.size(96.dp).graphicsLayer { val escala = 0.6f + 0.4f * celebracion.value; scaleX = escala; scaleY = escala }
            )
        }
        Text(
            "Entrenamiento terminado", color = PaletaMovil.Texto, fontSize = 28.sp, lineHeight = 32.sp, fontFamily = FuenteTitulo,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center
        )
        val kilos = resumen.pesoCentesimas / 100.0
        val peso = if (unidad == Unidad.KG) kilos else kilos / 0.45359237
        listOfNotNull(
            "Ejercicios" to if (resumen.ejercicios == 1) "1 ejercicio" else "${resumen.ejercicios} ejercicios",
            ("Series" to if (resumen.series == 1) "1 serie" else "${resumen.series} series").takeIf { resumen.series > 0 },
            ("Peso levantado" to String.format(Locale.US, "%,d ${unidad.simbolo}", peso.roundToLong())).takeIf { resumen.pesoCentesimas > 0 },
            resumen.minutos?.let { "Tiempo" to "$it min" }
        ).forEach { (etiqueta, valor) ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PaletaMovil.Campo).semantics(mergeDescendants = true) {}.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(etiqueta, color = PaletaMovil.TextoSecundario, fontSize = 15.sp, modifier = Modifier.weight(1f))
                Text(valor, color = PaletaMovil.Texto, fontSize = 22.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
            }
        }
        Button(onClick = onListo, shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text("Listo", fontSize = 18.sp, fontWeight = FontWeight.Black)
        }
    }
}
