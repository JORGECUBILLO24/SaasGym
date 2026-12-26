package com.saasgym.app.ui.screen

import com.saasgym.app.util.enviarSinRepetir
import com.saasgym.app.entrenamiento.Unidad
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.material3.TextButton
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.material.icons.rounded.CheckCircle
import com.saasgym.app.util.fechaLegible
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import com.saasgym.app.ui.theme.FuenteTitulo
import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.hardware.camera2.CameraManager
import android.util.Log
import android.util.Size as CameraSize
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.ShowChart
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.CreditCard
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.R
import com.saasgym.app.network.RecompensaRachaResponse
import com.saasgym.app.network.precioConDescuento
import com.saasgym.app.network.ActualizarFotoRequest
import com.saasgym.app.network.ContactoSocioRequest
import com.saasgym.app.network.AppConfigResponse
import com.saasgym.app.util.formatoMoneda
import com.saasgym.app.util.simboloMoneda
import com.saasgym.app.network.PedidoResponse
import com.saasgym.app.network.PedidoSocioRequest
import com.saasgym.app.ui.components.escalaAlPresionar
import com.saasgym.app.network.AsistenciaQrRequest
import com.saasgym.app.network.AsistenciaQrValidationResponse
import com.saasgym.app.network.CuentaBancariaApp
import com.saasgym.app.network.SolicitudPagoAppResponse
import com.saasgym.app.network.SolicitudTransferenciaAppRequest
import com.saasgym.app.network.CompraProductoAppRequest
import com.saasgym.app.network.ControlBiometricoResponse
import com.saasgym.app.network.DashboardResponse
import com.saasgym.app.network.EjercicioRutinaResponse
import com.saasgym.app.network.TipoMembresiaResponse
import com.saasgym.app.network.PagoSocioResponse
import com.saasgym.app.network.NotificacionResponse
import com.saasgym.app.network.PerfilActualResponse
import com.saasgym.app.network.PlanSiguienteRequest
import com.saasgym.app.network.PlanSiguienteResponse
import com.saasgym.app.network.ProductoCatalogoResponse
import com.saasgym.app.network.RegistroProgresoRequest
import com.saasgym.app.network.EsperaServidor
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SessionStore
import com.saasgym.app.datos.DatosLocales
import com.saasgym.app.datos.DatosSocio
import com.saasgym.app.entrenamiento.cuantosEjercicios
import com.saasgym.app.entrenamiento.delDia
import com.saasgym.app.entrenamiento.dia
import com.saasgym.app.entrenamiento.diaSemanaDe
import com.saasgym.app.entrenamiento.nombreDia
import com.saasgym.app.entrenamiento.porDia
import com.saasgym.app.entrenamiento.proximoDia
import com.saasgym.app.entrenamiento.textoQueSigue
import com.saasgym.app.network.mensajeDeError
import com.saasgym.app.network.RutinaResumenResponse
import com.saasgym.app.util.comprimirParaPerfil
import com.saasgym.app.util.rotarLuminancia
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.zxing.BinaryBitmap
import com.google.zxing.qrcode.QRCodeReader
import com.google.zxing.ReaderException
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

// ─── Colores del sistema ────────────────────────────────────────────────────
// La paleta vive en ComponentesMovil (PaletaMovil), compartida con la pantalla del entrenador.
private val Negro: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Fondo
private val SuperficieOscura: Color @Composable @ReadOnlyComposable get() = PaletaMovil.TarjetaOscura
private val Superficie: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Campo
private val BordeSutil: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Borde
private val GrisTexto: Color @Composable @ReadOnlyComposable get() = PaletaMovil.TextoSecundario
internal val VerdeEstado: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Verde
private val AmbarEstado: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Ambar

// ─── Modelos internos ──────────────────────────────────────────────────────
private data class EjercicioSocio(
    val ejercicioId: Long,
    val nombre: String,
    val detalle: String,
    val zona: String,
    val completado: Boolean = false,
    val gifUrl: String? = null,
    val datos: List<DatoEjercicio> = emptyList(),
    val instrucciones: List<String> = emptyList(),
    /** 1 es lunes; null si toca siempre. */
    val dia: Int? = null
)

private data class RutinaSocio(
    val id: String,
    val nombre: String,
    val objetivo: String,
    val dificultad: String,
    val dias: Int,
    val foco: String,
    val progreso: Float,
    val ejercicios: List<EjercicioSocio>,
    val imagenUrl: String? = null
) {
    fun deHoy(hoy: Int) = delDia(ejercicios, hoy) { it.dia }
    fun sigue(hoy: Int) = proximoDia(ejercicios, hoy) { it.dia }

    /**
     * Qué decir cuando lo de hoy ya está marcado; null si falta algo. El check es semanal, así
     * que solo se afirma «hoy» si todo lo marcado es del día de hoy.
     */
    fun hecho(hoy: Int): String? {
        val deHoy = deHoy(hoy)
        return when {
            deHoy.isEmpty() || deHoy.any { !it.completado } -> null
            deHoy.all { it.dia == hoy } -> "Completado hoy"
            else -> "Completado esta semana"
        }
    }
}

/** Qué día de la semana es hoy en el gimnasio; cambia solo si la app sigue abierta a medianoche. */
@Composable
private fun diaDeHoy(): Int {
    val ciclo = LocalLifecycleOwner.current
    val hoy by produceState(diaSemanaDe(hoyIso()), ciclo) {
        ciclo.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { while (true) { value = diaSemanaDe(hoyIso()); delay(60_000) } }
    }
    return hoy
}


private fun EjercicioRutinaResponse.detalleTexto(unidad: Unidad): String {
    val partes = if (tipoEjercicio == "Cardio") {
        listOfNotNull(
            duracionSegundos?.let { formatoTiempo(it) },
            velocidadNivel?.let { "${it} vel/nivel" },
            inclinacion?.let { "${it}% incl" },
            distanciaMetros?.let { "${it}m" },
            tiempoDescansoSegundos?.let { "${it}s descanso" }
        )
    } else {
        listOfNotNull(
            series?.let { "$it series" },
            repeticiones?.let { "$it reps" },
            pesoSugeridoKg?.let { pesoEn(it, unidad) },
            duracionSegundos?.let { formatoTiempo(it) },
            tiempoDescansoSegundos?.let { "${it}s descanso" }
        )
    }
    return partes.joinToString(" · ").ifBlank { "—" }
}

/**
 * El nombre con el que se ve cada rutina. Si dos se llaman igual se les agrega la fecha; si
 * tampoco así se distinguen, el entrenador, y en último caso un número.
 */
internal fun nombresDeRutinas(rutinas: List<RutinaResumenResponse>): List<String> {
    val nombres = rutinas.mapIndexed { i, r ->
        r.nombre?.ifBlank { null } ?: r.objetivo?.ifBlank { null } ?: "Rutina ${i + 1}"
    }
    val marcas = listOf<(RutinaResumenResponse) -> String?>(
        { fechaLegible(it.fechaAsignacion ?: it.fechaInicio) },
        { it.entrenador?.ifBlank { null } }
    )
    return nombres.mapIndexed { i, nombre ->
        val iguales = nombres.indices.filter { nombres[it] == nombre }
        if (iguales.size == 1) return@mapIndexed nombre
        val marca = marcas.firstNotNullOfOrNull { marcaDe ->
            iguales.map { marcaDe(rutinas[it]) }.takeIf { m -> null !in m && m.distinct().size == m.size }
        }
        "$nombre · ${marca?.get(iguales.indexOf(i)) ?: (iguales.indexOf(i) + 1)}"
    }
}

private fun RutinaResumenResponse.toRutinaSocio(index: Int, unidad: Unidad): RutinaSocio {
    val ejerciciosMapeados = ejercicios.orEmpty().mapNotNull { e ->
        val ejercicioId = e.ejercicioId ?: return@mapNotNull null
        EjercicioSocio(
            ejercicioId = ejercicioId,
            nombre = e.ejercicio ?: "Ejercicio ${index + 1}",
            detalle = e.detalleTexto(unidad),
            zona = e.grupoMuscular ?: "General",
            completado = e.completadoEstaSemana ?: false,
            gifUrl = e.gifUrl,
            datos = datosEjercicio(e.tipoEjercicio, e.series, e.repeticiones, e.pesoSugeridoKg, e.duracionSegundos, e.tiempoDescansoSegundos, unidad),
            instrucciones = e.instrucciones.orEmpty(),
            dia = e.dia
        )
    }
    val zonas = ejerciciosMapeados.map { it.zona }.distinct().take(3).joinToString(" · ")
    return RutinaSocio(
        id = id.orEmpty(),
        nombre = nombre?.ifBlank { null } ?: objetivo?.ifBlank { null } ?: "Rutina ${index + 1}",
        objetivo = objetivo ?: "—",
        dificultad = tipoLegible(tipoRutina?.ifBlank { null }) ?: "Asignada",
        dias = ejerciciosMapeados.size,
        foco = zonas.ifBlank { "—" },
        progreso = (progresoSemana ?: 0.0).toFloat(),
        ejercicios = ejerciciosMapeados,
        imagenUrl = imagenUrl
    )
}

// Formatea valores nullable de API: null → "—"
private fun String?.apiValor(fallback: String = "—") =
    this?.trim()?.ifBlank { null } ?: fallback

private fun Double?.apiValor(unit: String = "") =
    this?.let { "$it$unit" } ?: "—"

private fun Int?.apiValor() = this?.toString() ?: "—"

/** La API solo manda vencimiento si hay una membresía activa. Sin dashboard no se sabe. */
private fun DashboardResponse?.sinPlan() = this != null && fechaVencimiento.isNullOrBlank()

/** Quien armó la última rutina; la API manda «N/A» si no hay ninguna. */
private fun DashboardResponse?.entrenador() = this?.nombreEntrenador?.takeUnless { it.isBlank() || it == "N/A" }

/** Motivo para personas cuando una sección no carga (nada de "Error HTTP 500"). */
internal fun motivoFallo(codigo: Int?): String = when (codigo) {
    // Solo se culpa a la red cuando de verdad no la hay.
    null -> if (RetrofitClient.hayInternet()) "El servidor no respondió. Inténtalo en un momento." else EsperaServidor.SIN_INTERNET
    401 -> "Tu sesión expiró."
    403 -> "Tu cuenta no tiene acceso a esta sección."
    404 -> "No se encontró la información."
    in 500..599 -> "El servidor no respondió. Inténtalo en un momento."
    else -> "No se pudo cargar (código $codigo)."
}

private fun simboloMonedaApp(appConfig: AppConfigResponse) = simboloMoneda(appConfig.currency)

private fun montoTexto(valor: Double?, appConfig: AppConfigResponse): String =
    valor?.let { formatoMoneda(it, appConfig.currency) } ?: "—"

/** La API guarda «Definicion» sin tilde. */
internal fun tipoLegible(tipo: String?): String? = if (tipo.equals("Definicion", ignoreCase = true)) "Definición" else tipo

/** El nombre del plan bajo un título «Membresía», sin repetir la palabra. Null si no viene ninguno. */
internal fun nombreDePlan(nombre: String?): String? {
    val limpio = nombre?.trim()?.ifBlank { null } ?: return null
    if (limpio.startsWith("Sin membres", ignoreCase = true)) return "Sin plan activo"
    return limpio.replaceFirst(Regex("^membres[ií]a\\s+", RegexOption.IGNORE_CASE), "").replaceFirstChar { it.uppercase() }
}

/** Etiqueta y color del estado de un pago, según lo que guarda la API. */
@Composable
@ReadOnlyComposable
private fun estadoPago(estado: String?): Pair<String, Color> = when (estado?.trim()?.lowercase()) {
    null, "", "confirmado" -> "Pagado" to PaletaMovil.Verde
    "pendiente" -> "En revisión" to AmbarEstado
    "rechazado", "rechazada" -> "Rechazado" to PaletaMovil.Error
    "anulado", "anulada" -> "Anulado" to GrisTexto
    else -> estado.trim() to GrisTexto
}

// ─── Pantalla principal ────────────────────────────────────────────────────
@Composable
fun PantallaUsuario(
    usuario: String = "Socio",
    onCerrarSesion: () -> Unit = {},
    socioId: String,
    appConfig: AppConfigResponse,
    onEntrenar: (rutinaId: String) -> Unit = {},
    onAbrirMensajes: () -> Unit = {},
    mensajesNoLeidos: Int = 0,
    /** La pestaña elegida en la barra de Mensajes; -1 si no se vino de ahí. */
    irA: Int = -1,
    onFue: () -> Unit = {}
) {
    var seccionActual by rememberSaveable { mutableStateOf(0) }
    var subPantalla by rememberSaveable { mutableStateOf("") }
    // Día que se abre en Comidas cuando se llega desde el archivo de Progreso.
    var fechaComidas by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(irA) { if (irA >= 0) { seccionActual = irA; subPantalla = ""; onFue() } }
    // El id y no la posición: la lista puede cambiar por detrás.
    var rutinaElegida by rememberSaveable { mutableStateOf<String?>(null) }

    val rutinas = remember { mutableStateListOf<RutinaSocio>() }
    var subida by remember { mutableStateOf(DatosSocio()) }
    var dashboard by remember { mutableStateOf<DashboardResponse?>(null) }
    var perfilActual by remember { mutableStateOf<PerfilActualResponse?>(null) }
    // Null: la API todavía no lo confirmó. Vacío: confirmó que no hay.
    var pagos by remember { mutableStateOf<List<PagoSocioResponse>?>(null) }
    var notificaciones by remember { mutableStateOf<List<NotificacionResponse>?>(null) }
    var productos by remember { mutableStateOf<List<ProductoCatalogoResponse>?>(null) }
    var rutinasConfirmadas by remember { mutableStateOf(false) }
    var progreso by remember { mutableStateOf<List<ControlBiometricoResponse>>(emptyList()) }
    var conComidas by rememberSaveable { mutableStateOf(true) }
    var tiposMembresia by remember { mutableStateOf<List<TipoMembresiaResponse>?>(null) }
    var errorMarcarAviso by remember { mutableStateOf<String?>(null) }
    var refreshKey by remember { mutableStateOf(0) }
    var cargando by remember { mutableStateOf(true) }
    // Solo la primera carga tapa la pantalla. Las recargas (después de pagar, reintentar)
    // pasan por debajo: antes cada recarga sacaba al socio de la pantalla en la que estaba.
    var cargadoUnaVez by remember { mutableStateOf(false) }
    val espera = remember { EsperaPantalla() }
    /** Se pidió deslizando: el indicador se queda hasta que termine esa carga. */
    var jalado by remember { mutableStateOf(false) }
    var confirmarSalida by remember { mutableStateOf(false) }
    val erroresCarga = remember { mutableStateMapOf<String, String>() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val datosLocales = remember { DatosLocales.de(context) }
    val repositorio = datosLocales.repositorio
    val cuenta = remember(socioId) { SessionStore.ultimaCuenta(context)?.takeIf { it.usuarioId == socioId } }
    // Mensaje local para el flujo de foto de perfil: NO reutiliza `error`, ya que
    // `error != null` reemplaza toda la pantalla (PantallaError) — no queremos que
    // un fallo al subir la foto saque al socio de la pestaña en la que está.
    var mensajeFoto by remember { mutableStateOf<String?>(null) }
    // Evita subidas superpuestas: mientras una foto está en proceso (comprimir + subir),
    // el botón se deshabilita para que no se pueda lanzar una segunda selección que
    // corra en paralelo y termine revirtiendo el resultado de la primera fuera de orden.
    var subiendoFoto by remember { mutableStateOf(false) }

    val seleccionarFoto = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val fotoAnterior = perfilActual?.fotoUrl
        subiendoFoto = true
        scope.launch {
            mensajeFoto = null
            try {
                val dataUrl = try {
                    withContext(Dispatchers.IO) {
                        val bitmap = context.contentResolver.openInputStream(uri).use {
                            BitmapFactory.decodeStream(it)
                        } ?: throw java.io.IOException("No se pudo leer la imagen.")
                        comprimirParaPerfil(bitmap)
                    }
                } catch (_: Exception) {
                    mensajeFoto = "No se pudo procesar la imagen."
                    return@launch
                }
                // Actualizacion optimista: refleja el cambio de inmediato
                perfilActual = perfilActual?.copy(fotoUrl = dataUrl)
                try {
                    val resp = RetrofitClient.apiService.actualizarFotoPerfil(ActualizarFotoRequest(dataUrl))
                    if (!resp.isSuccessful) {
                        throw java.io.IOException("No se pudo actualizar la foto (${resp.code()}).")
                    }
                } catch (_: Exception) {
                    // Revertir si la llamada falla
                    perfilActual = perfilActual?.copy(fotoUrl = fotoAnterior)
                    mensajeFoto = "No se pudo actualizar la foto."
                }
            } finally {
                subiendoFoto = false
            }
        }
    }

    val reintentarSubida: () -> Unit = { if (cuenta != null) datosLocales.alcance.launch { runCatching { repositorio.reintentarDetenidos(cuenta) } } }
    val descartarSubida: () -> Unit = { if (cuenta != null) datosLocales.alcance.launch { runCatching { repositorio.descartarDetenidos(cuenta) } } }

    // Primero lo guardado en el celular: si hay rutina, no se espera a la API. Con refreshKey,
    // «Reintentar» también vuelve a abrir la lectura si había fallado.
    val unidad = unidadDelSocio()
    LaunchedEffect(cuenta, refreshKey, unidad) {
        if (cuenta == null) { rutinas.clear(); subida = DatosSocio(); return@LaunchedEffect }
        repositorio.observar(cuenta)
            .catch { erroresCarga["Rutinas"] = "No se pudo leer lo guardado en el celular." }
            .collect { datos ->
                rutinas.clear()
                val nombres = nombresDeRutinas(datos.rutinas)
                rutinas.addAll(datos.rutinas.mapIndexed { i, rutina -> rutina.toRutinaSocio(i, unidad).copy(nombre = nombres[i]) })
                subida = datos.copy(rutinas = emptyList())
                if (rutinas.isNotEmpty()) cargadoUnaVez = true
            }
    }

    LaunchedEffect(socioId, refreshKey) {
        cargando = true
        erroresCarga.clear()
        suspend fun <T> cargar(nombre: String, llamada: suspend () -> retrofit2.Response<T>, aplicar: (T) -> Unit) {
            try {
                // Un pedido trabado no puede dejar la pantalla esperando: el cliente admite hasta
                // 300 s (para cuando el servidor despierta), aquí cada sección espera 30 s.
                val r = withTimeoutOrNull(30_000) { llamada() }
                val cuerpo = r?.body()
                if (r == null) erroresCarga[nombre] = motivoFallo(null)
                else if (!r.isSuccessful || cuerpo == null) erroresCarga[nombre] = motivoFallo(r.code())
                else aplicar(cuerpo)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) { erroresCarga[nombre] = motivoFallo(null) }
        }
        // En paralelo: antes eran ocho pedidos uno detrás de otro y la pantalla tardaba la suma.
        // La pantalla se muestra en cuanto llega el inicio; las demás secciones se completan solas.
        try {
        val sinServidor = espera.esperar()
        if (sinServidor != null) erroresCarga["Tus datos"] = sinServidor
        else coroutineScope {
            launch {
                cargar("Inicio", { RetrofitClient.apiService.obtenerDashboardSocio(socioId) }) { dashboard = it }
                cargadoUnaVez = true
            }
            launch { cargar("Perfil", { RetrofitClient.apiService.obtenerPerfilActual() }) { perfilActual = it } }
            launch {
                // Se guarda en el celular y la pantalla la recibe de ahí.
                if (cuenta != null) cargar("Rutinas", { repositorio.actualizar(cuenta) }) { rutinasConfirmadas = true }
            }
            launch {
                // Para tener «la vez pasada» al entrenar sin red. Si falla no se avisa: se vuelve a pedir al entrenar.
                if (cuenta != null) try {
                    withTimeoutOrNull(30_000) { datosLocales.registro.actualizarResumen(cuenta) }
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                }
            }
            launch { cargar("Pagos", { RetrofitClient.apiService.obtenerPagosSocio(socioId) }) { pagos = it } }
            launch { cargar("Avisos", { RetrofitClient.apiService.obtenerNotificaciones() }) { notificaciones = it } }
            launch { cargar("Tienda", { RetrofitClient.apiService.listarProductosCatalogo() }) { productos = it } }
            launch { cargar("Progreso", { RetrofitClient.apiService.obtenerProgresoSocio(socioId) }) { progreso = it } }
            launch { cargar("Membresías", { RetrofitClient.apiService.listarTiposMembresia() }) { tiposMembresia = it } }
            launch { conComidas = withTimeoutOrNull(30_000) { hayComidasQueMostrar(RetrofitClient.apiService) } ?: true }
        }
        } finally {
            cargando = false
            cargadoUnaVez = true
            jalado = false
        }
    }
    // Mientras el servidor despierta no se tapa la pantalla: se ve lo guardado en el celular.
    LaunchedEffect(espera.activando) { if (espera.activando) cargadoUnaVez = true }
    // La misma para «Reintentar» y para deslizar: nunca dos a la vez.
    fun recargar() { if (!cargando) refreshKey++ }

    // Por debajo y sin avisos: si falla, queda lo que ya se veía.
    RefrescarRutinaYPlan(seccionActual, cargado = cargadoUnaVez && !cargando) {
        suspend fun intentar(pedir: suspend () -> Unit) = try {
            withTimeoutOrNull(30_000) { pedir() }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        coroutineScope {
            launch { intentar { if (cuenta != null) repositorio.actualizar(cuenta) } }
            launch {
                intentar {
                    val r = RetrofitClient.apiService.obtenerDashboardSocio(socioId)
                    r.body()?.takeIf { r.isSuccessful }?.let { dashboard = it }
                }
            }
        }
    }

    // El botón atrás del teléfono vuelve a la pantalla anterior en vez de cerrar la app.
    BackHandler(enabled = subPantalla.isNotEmpty() || seccionActual != 0) {
        when {
            subPantalla == "comidas" && fechaComidas != null -> { subPantalla = "progreso"; fechaComidas = null }
            subPantalla.isNotEmpty() -> subPantalla = ""
            else -> seccionActual = 0
        }
    }

    if (confirmarSalida) DialogoCerrarSesion(
        series = subida.series.total, checks = subida.checks.total,
        subirTodo = datosLocales::subirTodo, haySesion = { SessionStore.cargar(context) != null },
        onCerrar = { confirmarSalida = false; onCerrarSesion() }, onCancelar = { confirmarSalida = false }
    )

    val hoy = diaDeHoy()
    val indiceElegida = indiceDeRutina(rutinas.map { it.id }, rutinaElegida)
    LaunchedEffect(indiceElegida, rutinas.isEmpty()) {
        // Vacía mientras se lee del celular. Si la elegida ya no está, se vuelve a la lista en vez
        // de cambiarla por otra bajo el dedo.
        if (rutinas.isNotEmpty() && indiceElegida < 0) {
            rutinaElegida = null
            if (subPantalla == "rutina_detalle") { subPantalla = ""; seccionActual = 1 }
        }
    }
    // Mientras no elija otra, la que tenga algo para hoy.
    val indiceRutina = if (rutinaElegida != null && indiceElegida >= 0) indiceElegida
        else rutinas.indexOfFirst { it.deHoy(hoy).isNotEmpty() }.coerceAtLeast(0)
    fun abrirRutina() {
        rutinaElegida = rutinas.getOrNull(indiceRutina)?.id
        subPantalla = "rutina_detalle"
    }

    LaunchedEffect(seccionActual) {
        if (seccionActual == 4 && !cargando) {
            try {
                val response = RetrofitClient.apiService.obtenerNotificaciones()
                val body = response.body()
                if (response.isSuccessful && body != null) {
                    notificaciones = body
                    erroresCarga.remove("Avisos")
                } else {
                    erroresCarga["Avisos"] = motivoFallo(response.code())
                }
            } catch (e: Exception) {
                erroresCarga["Avisos"] = motivoFallo(null)
            }
        }
        if (seccionActual == 2) {
            while (true) {
                if (!cargando) try {
                    val r = RetrofitClient.apiService.listarTiposMembresia()
                    val cuerpo = r.body()
                    if (r.isSuccessful && cuerpo != null) { tiposMembresia = cuerpo; erroresCarga.remove("Membresías") }
                    else erroresCarga["Membresías"] = motivoFallo(r.code())
                } catch (e: Exception) { erroresCarga["Membresías"] = motivoFallo(null) }
                delay(30_000)
            }
        }
    }

    val nombreMostrar = run {
        val n = listOfNotNull(perfilActual?.nombres, perfilActual?.apellidos)
            .filter { it.isNotBlank() }.joinToString(" ")
        n.ifBlank { dashboard?.nombreCompleto?.trim().orEmpty() }
    }.let { deLaApi ->
        // Sin conexión se saluda con el nombre de la última vez, no con el correo.
        LaunchedEffect(deLaApi) { if (deLaApi.isNotBlank()) SessionStore.guardarNombre(context, socioId, deLaApi) }
        deLaApi.ifBlank { remember(socioId) { SessionStore.nombre(context, socioId) } ?: usuario.substringBefore('@') }
    }
    val sinDato = if (cargando) CARGANDO else "—"
    val planActivo = tiposMembresia?.firstOrNull {
        it.nombre?.equals(dashboard?.tipoMembresia, ignoreCase = true) == true
    }

    val scrollPantalla = rememberScrollState()
    LaunchedEffect(seccionActual, subPantalla) { scrollPantalla.scrollTo(0) }
    // En Perfil la portada sube por detrás de la barra de estado; el resto la respeta, y también Perfil
    // cuando arriba va el aviso de que algo no cargó.
    val perfilABordes = cargadoUnaVez && seccionActual == 5 && subPantalla.isEmpty() && (erroresCarga.isEmpty() || cargando) && !espera.activando
    // En formularios y en el QR no se desliza: no se pierde lo que se está haciendo.
    val seDesliza = cargadoUnaVez && when (subPantalla) {
        "" -> seccionActual != 3
        "rutina_detalle", "progreso", "productos", "membresia" -> true
        else -> false
    }
    if (perfilABordes) IconosClaros()
    Scaffold(
        containerColor = Negro,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        bottomBar = {
            BarraInferior(
                items = itemsSocio(mensajesNoLeidos),
                // Pagos y Avisos se abren desde el inicio.
                seleccionado = if (seccionActual == 2 || seccionActual == 4) 0 else seccionActual,
                onSeleccionar = { destino ->
                    if (destino == 6) onAbrirMensajes() else { seccionActual = destino; subPantalla = "" }
                }
            )
        }
    ) { padding ->
        // Con el alto visible (sin la barra inferior) el perfil ocupa la pantalla justa.
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.fillMaxSize().background(Negro),
            contentAlignment = Alignment.TopCenter
        ) {
            val altoBarra = padding.calculateBottomPadding()
            val altoVisible = maxHeight - altoBarra
            Recargable(seDesliza, jalado, { jalado = true; recargar() }, Modifier.fillMaxSize(), bajoLaBarra = perfilABordes) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 640.dp)
                    .fillMaxHeight()
                    .imePadding()
                    .then(if (perfilABordes) Modifier else Modifier.statusBarsPadding())
                    .verticalScroll(scrollPantalla)
                    .padding(bottom = altoBarra)
            ) {
                espera.lleva?.let { AvisoActivando(it) }
                if (erroresCarga.isNotEmpty() && !cargando) {
                    AvisoCargaParcial(
                        secciones = erroresCarga.keys.toList(),
                        motivo = erroresCarga.values.first(),
                        onReintentar = ::recargar
                    )
                }
                when {
                    !cargadoUnaVez -> PantallaCargando("Cargando tu espacio en ${appConfig.nombreVisibleApp()}…")
                    else -> when {
                    subPantalla == "membresia" -> DetalleMembresiaUsuario(
                        appConfig = appConfig,
                        dashboard = dashboard,
                        plan = planActivo,
                        tipos = tiposMembresia,
                        sinDato = sinDato,
                        tipoMembresiaSiguienteId = perfilActual?.tipoMembresiaSiguienteId,
                        tipoMembresiaSiguiente = perfilActual?.tipoMembresiaSiguiente,
                        onPlanSiguienteActualizado = { actualizado ->
                            perfilActual = perfilActual?.copy(
                                tipoMembresiaSiguienteId = actualizado?.tipoMembresiaId,
                                tipoMembresiaSiguiente = actualizado?.tipoMembresia
                            )
                        },
                        onRenovar = { subPantalla = "renovar_membresia" },
                        onVolver = { subPantalla = "" }
                    )
                    subPantalla == "rutina_detalle" && indiceElegida in rutinas.indices ->
                        DetalleRutinaUsuario(
                            rutina = rutinas[indiceElegida],
                            hoy = hoy,
                            onToggleEjercicio = { rutinaId, ejercicio ->
                                // Se guarda en el celular, y de ahí se pinta y se sube cuando haya red.
                                // Fuera del alcance de la pantalla: salir enseguida no puede perder el toque.
                                if (cuenta != null) datosLocales.alcance.launch {
                                    try {
                                        repositorio.marcar(cuenta, rutinaId, ejercicio.ejercicioId, !ejercicio.completado, ejercicio.dia)
                                    } catch (_: Exception) {
                                        withContext(Dispatchers.Main) {
                                            Toast.makeText(context.applicationContext, "No se pudo guardar el check en el celular.", Toast.LENGTH_LONG).show()
                                        }
                                    }
                                }
                            },
                            subida = subida,
                            onReintentarSubida = reintentarSubida,
                            onDescartarSubida = descartarSubida,
                            onEntrenar = { onEntrenar(rutinas[indiceElegida].id) },
                            onVolver = { subPantalla = "" }
                        )
                    subPantalla == "progreso" -> ProgresoSocio(
                        recarga = refreshKey,
                        esperando = espera.activando,
                        progreso = progreso,
                        socioId = socioId,
                        onAbrirDia = { dia -> fechaComidas = dia; subPantalla = "comidas" },
                        onIrAObjetivo = { subPantalla = "objetivo" },
                        onVolver = { subPantalla = "" }
                    )
                    subPantalla == "comidas" -> ComidasUsuario(
                        onVolver = { subPantalla = if (fechaComidas != null) "progreso" else ""; fechaComidas = null },
                        onIrAObjetivo = { subPantalla = "objetivo" },
                        fechaInicial = fechaComidas,
                        planesConComidas = tiposMembresia.orEmpty().filter { it.incluyeComidas == true }.mapNotNull { it.nombre },
                        onVerPlanes = { fechaComidas = null; subPantalla = "membresia" }
                    )
                    subPantalla == "clases" -> ClasesSocio(onVolver = { subPantalla = "" })
                    subPantalla == "horario" -> HorarioGymUsuario(onVolver = { subPantalla = "" })
                    subPantalla == "objetivo" -> ObjetivoFisicoUsuario(
                        onVolver = { subPantalla = "" },
                        // El objetivo también registra el peso: se recarga para el "Peso reciente".
                        onRegistrado = { refreshKey++ },
                        conEntrenador = dashboard.entrenador() != null,
                        planesConFoto = tiposMembresia.orEmpty().filter { it.incluyeFotoFisico == true }.mapNotNull { it.nombre },
                        onVerPlanes = { subPantalla = "membresia" }
                    )
                    subPantalla == "productos" -> ProductosUsuario(
                        productos = productos,
                        recarga = refreshKey,
                        esperando = espera.activando,
                        sinDato = sinDato,
                        appConfig = appConfig,
                        onActualizado = { productos = it },
                        onVolver = { subPantalla = "" }
                    )
                    subPantalla == "editar_contacto" -> EditarContactoUsuario(
                        perfil = perfilActual,
                        onGuardado = { contacto ->
                            perfilActual = perfilActual?.copy(
                                email = contacto.email,
                                telefono = contacto.telefono,
                                direccion = contacto.direccion
                            )
                            subPantalla = ""
                        },
                        onCorreoCambiado = onCerrarSesion,
                        onVolver = { subPantalla = "" }
                    )
                    subPantalla == "renovar_membresia" -> RenovarMembresiaUsuario(
                        tipos = tiposMembresia,
                        appConfig = appConfig,
                        onRenovado = { refreshKey++ },
                        onVolver = { subPantalla = "" }
                    )
                    else -> AparecePestana(seccionActual) { when (seccionActual) {
                        0 -> TabInicio(
                            nombre = nombreMostrar,
                            desplazamiento = { scrollPantalla.value.toFloat() },
                            appConfig = appConfig,
                            dashboard = dashboard,
                            rutina = rutinas.getOrNull(indiceRutina),
                            hoy = hoy,
                            sinDato = sinDato,
                            rutinaPendiente = sinDato.takeUnless { rutinasConfirmadas },
                            recarga = refreshKey,
                            esperando = espera.activando,
                            avisosNoLeidos = contarAvisosNoLeidos(notificaciones.orEmpty()),
                            onAvisos = { seccionActual = 4 },
                            onMembresia = { subPantalla = "membresia" },
                            // Ahí están los ejercicios de hoy y el botón «Entrenar».
                            onRutina = { seccionActual = 1 },
                            onProgreso = { subPantalla = "progreso" },
                            onPago = { seccionActual = 2; subPantalla = "" },
                            onProductos = { subPantalla = "productos" },
                            onComidas = { subPantalla = "comidas" },
                            conComidas = conComidas,
                            comidasBloqueadas = dashboard != null && comidasConCandado(planActivo, dashboard.sinPlan(), tiposMembresia),
                            onObjetivo = { subPantalla = "objetivo" },
                            onHorario = { subPantalla = "horario" },
                            onClases = { subPantalla = "clases" }
                        )
                        1 -> {
                        Column(Modifier.padding(horizontal = 20.dp)) { AvisoSubida(subida, reintentarSubida, descartarSubida) }
                        TabRutinas(
                            rutinas = rutinas,
                            hoy = hoy,
                            pendiente = sinDato.takeUnless { rutinasConfirmadas },
                            rutinaSeleccionada = indiceRutina,
                            onSeleccionar = { rutinaElegida = rutinas.getOrNull(it)?.id },
                            onAbrirDetalle = ::abrirRutina,
                            onEntrenar = onEntrenar
                        )
                        }
                        2 -> TabPagos(
                            appConfig = appConfig,
                            dashboard = dashboard,
                            plan = planActivo,
                            pagos = pagos,
                            sinDato = sinDato,
                            onDetalles = { subPantalla = "membresia" },
                            onRenovar = { subPantalla = "renovar_membresia" }
                        )
                        3 -> TabQrAsistencia(appConfig = appConfig)
                        4 -> TabAvisos(
                            onVolver = { seccionActual = 0 },
                            avisos = notificaciones,
                            sinDato = sinDato,
                            error = erroresCarga["Avisos"],
                            mensajeAccion = errorMarcarAviso,
                            onReintentar = {
                                scope.launch {
                                    try {
                                        val response = RetrofitClient.apiService.obtenerNotificaciones()
                                        val body = response.body()
                                        if (!response.isSuccessful || body == null) {
                                            erroresCarga["Avisos"] = motivoFallo(response.code())
                                        } else {
                                            notificaciones = body
                                            erroresCarga.remove("Avisos")
                                        }
                                    } catch (e: Exception) {
                                        erroresCarga["Avisos"] = motivoFallo(null)
                                    }
                                }
                            },
                            onAbrir = { aviso ->
                                if (aviso.leida == true) return@TabAvisos
                                val id = aviso.id ?: return@TabAvisos
                                scope.launch {
                                    try {
                                        val response = RetrofitClient.apiService.marcarNotificacionLeida(id)
                                        if (!response.isSuccessful) {
                                            errorMarcarAviso = "No se pudo marcar el aviso como leído. ${motivoFallo(response.code())}"
                                            return@launch
                                        }
                                        notificaciones = notificaciones?.map {
                                            if (it.id == id) it.copy(leida = true) else it
                                        }
                                        errorMarcarAviso = null
                                    } catch (e: Exception) {
                                        errorMarcarAviso = "No se pudo marcar el aviso como leído. ${motivoFallo(null)}"
                                    }
                                }
                            }
                        )
                        5 -> TabPerfilCredencial(
                            altoMinimo = altoVisible,
                            nombre = nombreMostrar,
                            // «Sin…» y «0» solo si la API lo confirmó; si no respondió, no se sabe.
                            correo = perfilActual?.let { it.email.apiValor("Sin correo registrado") } ?: sinDato,
                            telefono = perfilActual?.let { it.telefono.apiValor("Sin registrar") } ?: sinDato,
                            direccion = perfilActual?.let { it.direccion.apiValor("Sin registrar") } ?: sinDato,
                            rol = perfilActual?.rol ?: "SOCIO", // se sabe por la sesión
                            estado = (perfilActual?.estadoAcceso ?: dashboard?.estadoAcceso).orEmpty(),
                            membresia = when {
                                dashboard.sinPlan() -> "Sin plan activo"
                                else -> nombreDePlan(dashboard?.tipoMembresia ?: perfilActual?.tipo)
                                    ?: if (dashboard == null) sinDato else "Sin plan activo"
                            },
                            vencimiento = if (dashboard.sinPlan()) "" else dashboard?.fechaVencimiento ?: sinDato,
                            entrenador = dashboard?.let { it.entrenador() ?: "Sin asignar" } ?: sinDato,
                            ejercicios = dashboard?.let { (it.totalEjercicios ?: 0).toString() } ?: sinDato,
                            sucursal = perfilActual?.let { it.sucursal.apiValor(sucursalPrincipalTexto(appConfig)) } ?: sinDato,
                            fotoUrl = perfilActual?.fotoUrl,
                            appConfig = appConfig,
                            mensajeFoto = mensajeFoto,
                            subiendoFoto = subiendoFoto,
                            onEditarContacto = {
                                // El formulario en blanco borraría los datos que no llegaron.
                                if (perfilActual != null) subPantalla = "editar_contacto"
                                else mensajeFoto = if (cargando) "Tus datos todavía están cargando." else "No se cargaron tus datos. Desliza para reintentar."
                            },
                            onCerrarSesion = { confirmarSalida = true },
                            onCambiarFoto = {
                                seleccionarFoto.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        ActivityResultContracts.PickVisualMedia.ImageOnly
                                    )
                                )
                            }
                        )
                        else -> {}
                    } }
                    }
                }
            }
            }
        }
    }
}

// ─── Carga y error ──────────────────────────────────────────────────────────
/** Aviso discreto cuando alguna sección no cargó; el resto de la app sigue usable. */
// ─── TAB: Inicio ───────────────────────────────────────────────────────────
@Composable
private fun TabInicio(
    nombre: String,
    appConfig: AppConfigResponse,
    dashboard: DashboardResponse?,
    rutina: RutinaSocio?,
    hoy: Int,
    sinDato: String,
    /** Qué poner en lugar de la rutina mientras no se sepa si tiene una; null si ya se sabe. */
    rutinaPendiente: String?,
    recarga: Int,
    esperando: Boolean,
    avisosNoLeidos: Int,
    onAvisos: () -> Unit,
    desplazamiento: () -> Float,
    onMembresia: () -> Unit,
    onRutina: () -> Unit,
    onProgreso: () -> Unit,
    onPago: () -> Unit,
    onProductos: () -> Unit,
    onComidas: () -> Unit,
    conComidas: Boolean,
    /** El plan no abre Comidas: sale con candado y lleva a ver qué planes la tienen. */
    comidasBloqueadas: Boolean,
    onObjetivo: () -> Unit,
    onHorario: () -> Unit,
    onClases: () -> Unit
) {
    val nombreCorto = nombre.trim().substringBefore(" ").ifBlank { "Socio" }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Hola, $nombreCorto", color = GrisTexto, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    EstadoBadge(dashboard?.estadoAcceso.apiValor())
                }
                Text("Vamos a entrenar", color = PaletaMovil.Texto, fontSize = 27.sp, lineHeight = 31.sp, letterSpacing = (-0.6).sp, fontWeight = FontWeight.Bold)
            }
            CampanaAvisos(avisosNoLeidos, onAvisos)
        }
        val deHoy = rutina?.deHoy(hoy).orEmpty()
        PortadaMovil(
            imagen = rutina?.imagenUrl?.takeIf { it.isNotBlank() } ?: appConfig.fondoLogin,
            modifier = Modifier.fillMaxWidth().heightIn(min = 242.dp),
            desplazamiento = desplazamiento
        ) {
            Surface(Modifier.align(Alignment.TopStart).padding(18.dp), color = Color.Black.copy(alpha = 0.35f), shape = CircleShape) {
                Text(if (rutina == null) "TU ESPACIO DE ENTRENAMIENTO" else "TU PLAN DE HOY · ${nombreDia(hoy).uppercase()}", color = Color.White, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            }
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp).padding(top = altoEtiquetaPortada()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(rutina?.nombre ?: if (rutinaPendiente != null) "Tu rutina" else "Todo empieza contigo", color = Color.White, fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                Text(when {
                    rutina == null -> rutinaPendiente ?: "Tu plan aparecerá aquí cuando te lo asignen."
                    deHoy.isNotEmpty() -> "${cuantosEjercicios(deHoy.size)} · ${rutina.dificultad}"
                    else -> "$HOY_NO_TOCA ${rutina.sigue(hoy)?.let(::textoQueSigue).orEmpty()}"
                }, color = Color(0xFFDEDEE3), fontSize = 13.sp)
                val press = remember { MutableInteractionSource() }
                Button(onClick = onRutina, interactionSource = press, modifier = Modifier.heightIn(min = 48.dp).escalaAlPresionar(press), shape = CircleShape, colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF17171B))) {
                    Icon(Icons.Rounded.FitnessCenter, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (rutina == null) "Mis rutinas" else if (deHoy.isEmpty()) "Ver mi rutina" else "Ver entrenamiento", fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(start = 6.dp).size(18.dp))
                }
            }
        }
        ResumenMetricas(listOf(
            "Ejercicios" to dashboard?.totalEjercicios.apiValor(),
            "Peso reciente" to (dashboard?.ultimoPesoKg?.let { pesoEn(it, unidadDelSocio()) } ?: "—")
        ))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AccionRapida("Mi plan", Icons.Rounded.CreditCard, Modifier.weight(1f), onMembresia)
            AccionRapida("Progreso", Icons.AutoMirrored.Rounded.ShowChart, Modifier.weight(1f), onProgreso)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AccionRapida("Pagos", Icons.Rounded.Payments, Modifier.weight(1f), onPago)
            AccionRapida("Tienda", Icons.Rounded.ShoppingCart, Modifier.weight(1f), onProductos)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (conComidas || comidasBloqueadas) AccionRapida("Comidas", Icons.Rounded.Restaurant, Modifier.weight(1f), bloqueada = comidasBloqueadas, onClick = onComidas)
            AccionRapida("Mi objetivo", Icons.Rounded.Flag, Modifier.weight(1f), onObjetivo)
        }
        TarjetaClases(onClases)
        TarjetaHorarioHoy(onHorario, recarga, esperando)
        ResumenMembresia(dashboard, onMembresia, sinDato)
    }
}

@Composable
internal fun ResumenMembresia(dashboard: DashboardResponse?, onClick: () -> Unit, sinDato: String = "—") {
    val sinPlan = dashboard.sinPlan()
    val interaccion = remember { MutableInteractionSource() }
    Surface(
        modifier = Modifier.fillMaxWidth().escalaAlPresionar(interaccion)
            .clickable(interactionSource = interaccion, indication = null, role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = SuperficieOscura,
        border = BorderStroke(1.dp, BordeSutil)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(38.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.CreditCard, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
            }
            Spacer(Modifier.width(11.dp))
            Column(Modifier.weight(1f)) {
                Text(if (sinPlan) "Sin plan activo" else dashboard?.tipoMembresia.apiValor("Membresía"), color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    if (sinPlan) "Renuévalo en Pagos o en recepción" else if (dashboard == null) sinDato else listOfNotNull(
                        dashboard?.fechaVencimiento?.takeIf { it.isNotBlank() }?.let { "Vence ${fechaMovil(it)}" },
                        dashboard.entrenador()?.let { "Entrena con $it" }
                    ).joinToString(" · ").ifBlank { "Consulta los datos de tu plan" },
                    color = GrisTexto,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Ver membresía", tint = GrisTexto, modifier = Modifier.size(20.dp))
        }
    }
}

// ─── TAB: Rutinas ──────────────────────────────────────────────────────────
@Composable
private fun TabRutinas(
    rutinas: List<RutinaSocio>,
    hoy: Int,
    pendiente: String?,
    rutinaSeleccionada: Int,
    onSeleccionar: (Int) -> Unit,
    onAbrirDetalle: () -> Unit,
    onEntrenar: (rutinaId: String) -> Unit
) {
    var ejercicioActivo by remember { mutableStateOf<EjercicioSocio?>(null) }
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
        SeccionHeader("Mis rutinas", "Tu plan de entrenamiento")
        Spacer(Modifier.height(16.dp))

        if (rutinas.isEmpty()) {
            if (pendiente != null) EstadoVacio("Tu rutina", pendiente)
            else EstadoVacio("Aún no tienes rutina", "Cuando tu entrenador te asigne un plan, aparecerá aquí con cada ejercicio y su demostración.")
            return@Column
        }

        if (rutinas.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                rutinas.forEachIndexed { i, r ->
                    Chip(r.nombre, i == rutinaSeleccionada) { onSeleccionar(i) }
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        val rutina = rutinas[rutinaSeleccionada]
        val deHoy = rutina.deHoy(hoy)

        rutina.imagenUrl?.takeIf { it.isNotBlank() }?.let { imagen ->
            PortadaMovil(imagen, Modifier.fillMaxWidth().height(190.dp)) {
                Text(rutina.nombre, color = PaletaMovil.Texto, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.align(Alignment.BottomStart).padding(18.dp))
            }
            Spacer(Modifier.height(12.dp))
        }
        // Tarjeta resumen rutina
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Superficie)
                .padding(20.dp)
        ) {
            Column {
                Text(rutina.nombre, color = PaletaMovil.Texto, fontSize = 28.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
                Text(rutina.objetivo, color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text("${cuantosEjercicios(rutina.dias)} en total · ${rutina.foco}", color = GrisTexto, fontSize = 13.sp)
                Spacer(Modifier.height(16.dp))
                BarraProgreso(rutina.progreso)
                Spacer(Modifier.height(16.dp))
                if (deHoy.isNotEmpty()) {
                    EntrenarOHecho(rutina.hecho(hoy)) { onEntrenar(rutina.id) }
                    Spacer(Modifier.height(12.dp))
                }
                OutlinedButton(
                    onClick = onAbrirDetalle,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    border = BorderStroke(1.dp, PaletaMovil.Borde),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Ver plan completo", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(Modifier.height(24.dp))
        if (deHoy.isEmpty()) {
            EstadoVacio(HOY_NO_TOCA, rutina.sigue(hoy)?.let(::textoQueSigue) ?: "Tu entrenador todavía no agregó ejercicios.")
            Spacer(Modifier.height(16.dp))
        }
        val lista = if (deHoy.isEmpty()) rutina.sigue(hoy)?.let { it.dia to it.ejercicios } else hoy to deHoy
        lista?.let { (dia, ejercicios) ->
            TituloDia(dia, hoy)
            ejercicios.forEach { ejercicio -> ItemEjercicio(ejercicio, onOpen = { ejercicioActivo = ejercicio }) }
        }
    }
    ejercicioActivo?.let { ejercicio ->
        DemostracionEjercicio(
            nombre = ejercicio.nombre,
            gifUrl = ejercicio.gifUrl,
            datos = ejercicio.datos,
            instrucciones = ejercicio.instrucciones
        ) { ejercicioActivo = null }
    }
}

// ─── TAB: Pagos ───────────────────────────────────────────────────────────
@Composable
private fun TabPagos(
    appConfig: AppConfigResponse,
    dashboard: DashboardResponse?,
    plan: TipoMembresiaResponse?,
    pagos: List<PagoSocioResponse>?,
    sinDato: String,
    onDetalles: () -> Unit,
    onRenovar: () -> Unit
) {
    val beneficios = plan?.beneficios.orEmpty().lines().map { it.trim() }.filter { it.isNotBlank() } + plan.funciones()
    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        SeccionHeader("Tu membresía", "Plan, renovaciones y movimientos")
        PortadaMovil(plan?.imagenUrl, Modifier.fillMaxWidth().height(196.dp), mostrarImagenFallback = false) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.CreditCard, null, tint = PaletaMovil.Texto, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.weight(1f))
                    EstadoBadge(dashboard?.estadoAcceso.apiValor())
                }
                Column {
                    Text(dashboard?.tipoMembresia.apiValor(if (dashboard == null) sinDato else "Sin plan activo"), color = PaletaMovil.Texto, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    Text(
                        dashboard?.fechaVencimiento?.takeIf { it.isNotBlank() }
                            ?.let { "Válida hasta el ${fechaMovil(it)}" }
                            ?: if (dashboard == null) "" else "Renueva tu plan para volver a entrenar",
                        color = Color(0xFFDEDEE3),
                        fontSize = 13.sp
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val press = remember { MutableInteractionSource() }
            Button(onClick = onRenovar, interactionSource = press, modifier = Modifier.weight(1f).heightIn(min = 50.dp).escalaAlPresionar(press), shape = RoundedCornerShape(16.dp)) { Text("Renovar plan", fontWeight = FontWeight.SemiBold) }
            OutlinedButton(onClick = onDetalles, modifier = Modifier.weight(1f).heightIn(min = 50.dp), shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, PaletaMovil.Borde)) { Text("Ver detalles", color = PaletaMovil.Texto) }
        }
        if (plan != null) {
            Surface(shape = RoundedCornerShape(16.dp), color = PaletaMovil.Tarjeta, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tu plan incluye", color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text("${plan.duracionDias ?: 0} días", color = GrisTexto, fontSize = 12.sp)
                    }
                    if (beneficios.isEmpty()) Text("Consulta los detalles de tu membresía.", color = GrisTexto, fontSize = 12.sp)
                    beneficios.take(3).forEach { beneficio ->
                        Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            Text("✓", color = PaletaMovil.Verde, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(beneficio, color = PaletaMovil.TextoSuave, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                    }
                    if (beneficios.size > 3) Text("Y ${beneficios.size - 3} más en Ver detalles", color = GrisTexto, fontSize = 12.sp)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Movimientos", color = PaletaMovil.Texto, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            pagos?.let { Text(if (it.size == 1) "1 pago" else "${it.size} pagos", color = GrisTexto, fontSize = 12.sp) }
        }
        Surface(shape = RoundedCornerShape(16.dp), color = PaletaMovil.Tarjeta) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                if (pagos.isNullOrEmpty()) Text(if (pagos == null) sinDato else "Tus pagos aparecerán aquí.", color = GrisTexto, modifier = Modifier.padding(vertical = 22.dp))
                pagos?.forEachIndexed { index, pago ->
                    val (etiquetaEstado, colorEstado) = estadoPago(pago.estado)
                    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Payments, null, tint = colorEstado, modifier = Modifier.size(23.dp))
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(pago.metodoPago.apiValor(), color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(fechaMovil(pago.fechaTransaccion), color = GrisTexto, fontSize = 12.sp)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(montoTexto(pago.monto, appConfig), color = PaletaMovil.Texto, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(etiquetaEstado, color = colorEstado, fontSize = 11.sp)
                        }
                    }
                    if (index < pagos.orEmpty().lastIndex) HorizontalDivider(color = PaletaMovil.Texto.copy(alpha = 0.07f))
                }
            }
        }
    }
}

// ─── Sub-pantallas ─────────────────────────────────────────────────────────
@Composable
internal fun DetalleMembresiaUsuario(
    appConfig: AppConfigResponse,
    dashboard: DashboardResponse?,
    plan: TipoMembresiaResponse?,
    /** Null: la API todavía no dijo qué planes hay. */
    tipos: List<TipoMembresiaResponse>?,
    tipoMembresiaSiguienteId: Int?,
    tipoMembresiaSiguiente: String?,
    onPlanSiguienteActualizado: (PlanSiguienteResponse?) -> Unit,
    onRenovar: () -> Unit,
    onVolver: () -> Unit,
    sinDato: String = "—"
) {
    val beneficios = plan?.beneficios.orEmpty().lines().map { it.trim() }.filter { it.isNotBlank() } + plan.funciones()
    val scope = rememberCoroutineScope()
    var menuPlanesAbierto by remember { mutableStateOf(false) }
    var guardandoPlan by remember { mutableStateOf(false) }
    var mensajePlan by remember { mutableStateOf<String?>(null) }
    var errorPlan by remember { mutableStateOf(false) }
    val planSiguienteNombre = tipoMembresiaSiguienteId?.let { id ->
        tipos?.firstOrNull { it.id == id }?.nombre
    } ?: tipoMembresiaSiguiente

    fun actualizarPlanSiguiente(id: Int?) {
        scope.launch {
            guardandoPlan = true
            mensajePlan = null
            errorPlan = false
            try {
                val respuesta = if (id == null) {
                    RetrofitClient.apiService.cancelarMiPlanSiguiente()
                } else {
                    RetrofitClient.apiService.elegirMiPlanSiguiente(PlanSiguienteRequest(id))
                }
                val cuerpo = respuesta.body()
                if (!respuesta.isSuccessful || cuerpo == null) {
                    throw java.io.IOException(
                        mensajeDeError(respuesta.errorBody()?.string())
                            ?: "No se pudo guardar el plan (${respuesta.code()})."
                    )
                }
                onPlanSiguienteActualizado(cuerpo)
                mensajePlan = if (id == null) "Se canceló el plan para el próximo período."
                else "Se guardó el plan para el próximo período."
            } catch (e: Exception) {
                mensajePlan = e.message ?: "No se pudo guardar el plan para el próximo período."
                errorPlan = true
            } finally {
                guardandoPlan = false
            }
        }
    }

    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
        BotonVolver(onVolver)
        Spacer(Modifier.height(16.dp))
        SeccionHeader("Tu plan", "Detalles y beneficios de tu membresía")
        Spacer(Modifier.height(16.dp))
        PortadaMovil(plan?.imagenUrl, Modifier.fillMaxWidth().height(210.dp), mostrarImagenFallback = false) {
            Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.SpaceBetween) {
                EstadoBadge(dashboard?.estadoAcceso.apiValor())
                Column {
                    Text(dashboard?.tipoMembresia.apiValor(if (dashboard == null) sinDato else "Sin plan activo"), color = PaletaMovil.Texto, fontSize = 27.sp, fontWeight = FontWeight.Bold)
                    dashboard?.fechaVencimiento?.takeIf { it.isNotBlank() }?.let {
                        Text("Vence el ${fechaMovil(it)}", color = PaletaMovil.TextoSuave, fontSize = 13.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        if (plan != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(Modifier.weight(1f), shape = RoundedCornerShape(16.dp), color = PaletaMovil.Tarjeta) {
                    Column(Modifier.padding(16.dp)) {
                        Text("DURACIÓN", color = GrisTexto, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text("${plan.duracionDias ?: 0} días", color = PaletaMovil.Texto, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Surface(Modifier.weight(1f), shape = RoundedCornerShape(16.dp), color = PaletaMovil.Tarjeta) {
                    Column(Modifier.padding(16.dp)) {
                        Text("PRECIO", color = GrisTexto, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(montoTexto(plan.precio, appConfig), color = PaletaMovil.Texto, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
        Text("Beneficios", color = PaletaMovil.Texto, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Surface(shape = RoundedCornerShape(16.dp), color = PaletaMovil.Tarjeta, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (beneficios.isEmpty()) Text(if (tipos == null || dashboard == null) sinDato else "Este plan todavía no tiene beneficios descritos.", color = GrisTexto, fontSize = 13.sp)
                beneficios.forEach { beneficio ->
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("✓", color = PaletaMovil.Verde, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Text(beneficio, color = PaletaMovil.Texto, fontSize = 14.sp, lineHeight = 20.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        FilaDato("Entrenador", dashboard?.let { it.entrenador() ?: "Sin asignar" } ?: sinDato)
        FilaDato("Rutina objetivo", dashboard?.objetivoRutina.apiValor())
        Spacer(Modifier.height(20.dp))
        val sinPlan = dashboard.sinPlan()
        if (sinPlan) {
            Text("No tienes un plan activo. Toca «Renovar plan» para pagar por transferencia, o pasa por recepción.",
                color = PaletaMovil.Texto, fontSize = 14.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(12.dp))
            Button(onClick = onRenovar, modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp), shape = RoundedCornerShape(16.dp)) {
                Text("Renovar plan", fontWeight = FontWeight.SemiBold)
            }
            // Sin plan solo queda algo que mostrar abajo si ya había elegido el próximo.
            if (planSiguienteNombre == null) return@Column
            Spacer(Modifier.height(20.dp))
        }
        Text("Plan para el próximo período", color = PaletaMovil.Texto, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            if (sinPlan) "El plan elegido se aplicará cuando pagues la próxima membresía."
            else "Tu plan actual seguirá vigente hasta su vencimiento. El plan elegido se aplicará cuando pagues la próxima membresía.",
            color = GrisTexto,
            fontSize = 13.sp,
            lineHeight = 19.sp
        )
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = { menuPlanesAbierto = true },
                enabled = !guardandoPlan && tipos.orEmpty().any { it.id != null },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text(
                    planSiguienteNombre ?: "Selecciona un plan",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            DropdownMenu(
                expanded = menuPlanesAbierto,
                onDismissRequest = { menuPlanesAbierto = false },
                modifier = Modifier.fillMaxWidth()
            ) {
                tipos.orEmpty().forEach { tipo ->
                    val tipoId = tipo.id ?: return@forEach
                    DropdownMenuItem(
                        text = { Text(tipo.nombre.orEmpty()) },
                        onClick = {
                            menuPlanesAbierto = false
                            actualizarPlanSiguiente(tipoId)
                        }
                    )
                }
            }
        }
        if (tipos != null && tipos.none { it.id != null }) {
            Text("No hay planes disponibles para elegir.", color = GrisTexto, fontSize = 13.sp)
        }
        if (tipoMembresiaSiguienteId != null) {
            TextButton(
                onClick = { actualizarPlanSiguiente(null) },
                enabled = !guardandoPlan,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Cancelar elección")
            }
        }
        mensajePlan?.let {
            Text(it, color = if (errorPlan) MaterialTheme.colorScheme.error else PaletaMovil.Verde)
        }
    }
}

/** Lo que falta subir y lo que la API no aceptó. No aparece si todo está subido. */
@Composable
private fun AvisoSubida(subida: DatosSocio, onReintentar: () -> Unit, onDescartar: () -> Unit) {
    textoPorSubir(subida.porSubir)?.let {
        Spacer(Modifier.height(16.dp))
        Text(it, color = GrisTexto, fontSize = 13.sp)
    }
    var confirmarDescarte by remember { mutableStateOf(false) }
    if (confirmarDescarte) {
        AlertDialog(
            onDismissRequest = { confirmarDescarte = false },
            title = { Text("¿Descartar lo que no se pudo subir?", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
            text = { Text("Se borra de este celular y no se podrá recuperar.", color = GrisTexto) },
            confirmButton = { TextButton(onClick = { confirmarDescarte = false; onDescartar() }) { Text("Descartar", color = PaletaMovil.Error) } },
            dismissButton = { TextButton(onClick = { confirmarDescarte = false }) { Text("Cancelar", color = GrisTexto) } },
            containerColor = Superficie
        )
    }
    textoDetenidos(subida.series, subida.checks, subida.motivo)?.let {
        Spacer(Modifier.height(16.dp))
        Text(it, color = PaletaMovil.Error, fontSize = 13.sp, lineHeight = 18.sp)
        Row {
            TextButton(onClick = onReintentar, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Reintentar", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            TextButton(onClick = { confirmarDescarte = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Descartar", color = GrisTexto)
            }
        }
    }
}

@Composable
private fun BotonEntrenar(onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 54.dp), shape = RoundedCornerShape(12.dp)) {
        Icon(Icons.Rounded.FitnessCenter, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text("Entrenar", fontSize = 16.sp, fontWeight = FontWeight.Bold)
    }
}

/** Con lo de hoy terminado ya no se invita a entrenar: se dice, y repetir queda a un toque. */
@Composable
private fun EntrenarOHecho(hecho: String?, onEntrenar: () -> Unit) {
    if (hecho == null) {
        BotonEntrenar(onEntrenar)
        return
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 40.dp)) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = VerdeEstado, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(hecho, color = VerdeEstado, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        TextButton(onClick = onEntrenar, modifier = Modifier.heightIn(min = 48.dp)) {
            Text("Repetir entrenamiento", color = GrisTexto, fontSize = 13.sp)
        }
    }
}

private const val HOY_NO_TOCA = "Hoy no te toca entrenar."

/** «Hoy, martes», «Jueves» o «Cualquier día». */
@Composable
private fun TituloDia(dia: Int?, hoy: Int) {
    Text(
        when (dia) { null -> "Cualquier día"; hoy -> "Hoy, ${nombreDia(dia).lowercase()}"; else -> nombreDia(dia) },
        color = if (dia == hoy) MaterialTheme.colorScheme.primary else GrisTexto, fontSize = 13.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 10.dp).semantics { heading() }
    )
}

@Composable
private fun DetalleRutinaUsuario(
    rutina: RutinaSocio,
    hoy: Int,
    onToggleEjercicio: (rutinaId: String, EjercicioSocio) -> Unit,
    subida: DatosSocio,
    onReintentarSubida: () -> Unit,
    onDescartarSubida: () -> Unit,
    onEntrenar: () -> Unit,
    onVolver: () -> Unit
) {
    // El id y el día y no una copia del ejercicio: así el check de la hoja refleja el estado actualizado,
    // y no cambia de ejercicio si la rutina se actualiza por detrás.
    var ejercicioActivo by remember { mutableStateOf<Pair<Long, Int?>?>(null) }
    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
        BotonVolver(onVolver)
        Spacer(Modifier.height(16.dp))
        SeccionHeader(rutina.nombre, rutina.objetivo)
        Spacer(Modifier.height(16.dp))

        rutina.imagenUrl?.takeIf { it.isNotBlank() }?.let { imagen ->
            PortadaMovil(imagen, Modifier.fillMaxWidth().height(210.dp)) {}
            Spacer(Modifier.height(16.dp))
        }
        // Ring de progreso
        Row(verticalAlignment = Alignment.CenterVertically) {
            RingProgreso(rutina.progreso, Modifier.size(80.dp))
            Spacer(Modifier.width(16.dp))
            Column {
                Text(cuantosEjercicios(rutina.ejercicios.size), color = PaletaMovil.Texto, fontSize = 24.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
                Text(rutina.foco, color = GrisTexto, fontSize = 13.sp)
                Text(rutina.dificultad, color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (rutina.deHoy(hoy).isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            EntrenarOHecho(rutina.hecho(hoy), onEntrenar)
        }
        AvisoSubida(subida, onReintentarSubida, onDescartarSubida)

        porDia(rutina.ejercicios) { it.dia }.forEach { (dia, ejercicios) ->
            Spacer(Modifier.height(24.dp))
            TituloDia(dia, hoy)
            ejercicios.forEach { e ->
                ItemEjercicio(
                    ejercicio = e,
                    onOpen = { ejercicioActivo = e.ejercicioId to e.dia },
                    onToggleCompletion = { onToggleEjercicio(rutina.id, e) }
                )
            }
        }
    }
    ejercicioActivo?.let { (id, dia) ->
        val ejercicio = rutina.ejercicios.firstOrNull { it.ejercicioId == id && it.dia == dia } ?: return@let
        DemostracionEjercicio(
            nombre = ejercicio.nombre,
            gifUrl = ejercicio.gifUrl,
            datos = ejercicio.datos,
            instrucciones = ejercicio.instrucciones,
            completado = ejercicio.completado,
            onToggleCompletado = { onToggleEjercicio(rutina.id, ejercicio) }
        ) { ejercicioActivo = null }
    }
}



// ─── Renovar / pagar membresia (socio desde la app) ─────────────────────────
// El pago desde la app es solo por transferencia: el socio elige el plan y la cuenta del
// gimnasio (las publica administración en la web), transfiere y reporta la referencia.
// La membresía se activa cuando recepción confirma el dinero en el banco.
@Composable
internal fun RenovarMembresiaUsuario(
    tipos: List<TipoMembresiaResponse>?,
    appConfig: AppConfigResponse,
    onRenovado: () -> Unit,
    onVolver: () -> Unit
) {
    val scope = rememberCoroutineScope()
    @Suppress("DEPRECATION")
    val portapapeles = androidx.compose.ui.platform.LocalClipboardManager.current
    val navegador = androidx.compose.ui.platform.LocalUriHandler.current
    var seleccionId by remember { mutableStateOf<Int?>(null) }
    var cuentaId by remember { mutableStateOf<String?>(null) }
    var referencia by remember { mutableStateOf("") }
    var cuentas by remember { mutableStateOf<List<CuentaBancariaApp>>(emptyList()) }
    var solicitudes by remember { mutableStateOf<List<SolicitudPagoAppResponse>>(emptyList()) }
    var cargando by remember { mutableStateOf(true) }
    var procesando by remember { mutableStateOf(false) }
    // Separados a propósito: antes un fallo al ENVIAR usaba el mismo estado que un fallo al
    // CARGAR, y el formulario completo desaparecía detrás de un "Reintentar".
    var errorCarga by remember { mutableStateOf<String?>(null) }
    var errorEnvio by remember { mutableStateOf<String?>(null) }
    var enviada by remember { mutableStateOf<SolicitudPagoAppResponse?>(null) }
    var copiado by remember { mutableStateOf<String?>(null) }
    var intentoCarga by remember { mutableIntStateOf(0) }
    // Descuento por racha ganado: el socio transfiere el precio con descuento, el mismo que
    // registra la API al reportar la transferencia. Si la racha no carga, se muestra el precio normal.
    var descuentoRacha by remember { mutableStateOf<RecompensaRachaResponse?>(null) }

    LaunchedEffect(intentoCarga) {
        cargando = true; errorCarga = null
        try {
            val respCuentas = RetrofitClient.apiService.cuentasBancarias()
            val respSolicitudes = RetrofitClient.apiService.misSolicitudesPago()
            val listaCuentas = respCuentas.body()
            val listaSolicitudes = respSolicitudes.body()
            if (!respCuentas.isSuccessful || listaCuentas == null) {
                errorCarga = "No se pudieron cargar las cuentas del gimnasio. ${motivoFallo(respCuentas.code())}"
            } else if (!respSolicitudes.isSuccessful || listaSolicitudes == null) {
                errorCarga = "No se pudo revisar si tienes un pago en revisión. ${motivoFallo(respSolicitudes.code())}"
            } else {
                cuentas = listaCuentas
                solicitudes = listaSolicitudes
                if (cuentas.size == 1) cuentaId = cuentas.first().id
            }
        } catch (e: Exception) {
            errorCarga = motivoFallo(null)
        } finally {
            cargando = false
        }
        descuentoRacha = try {
            RetrofitClient.apiService.miRacha().body()?.descuentoVigente
        } catch (e: Exception) {
            null
        }
    }

    val pendiente = enviada ?: solicitudes.firstOrNull { it.estado == "Pendiente" }
    val ultimaRechazada = solicitudes.firstOrNull()?.takeIf { it.estado == "Rechazada" }

    fun enviar() {
        val id = seleccionId
        val cuenta = cuentaId
        val ref = referencia.trim()
        when {
            id == null -> { errorEnvio = "Selecciona un plan"; return }
            cuenta == null -> { errorEnvio = "Elige la cuenta a la que transferiste"; return }
            ref.length < 3 -> { errorEnvio = "Escribe el número de referencia de tu transferencia"; return }
        }
        if (procesando) return
        procesando = true
        errorEnvio = null
        scope.launch {
            try {
                val resp = RetrofitClient.apiService.reportarTransferencia(
                    SolicitudTransferenciaAppRequest(tipoMembresiaId = id!!, cuentaBancariaId = cuenta!!, referencia = ref)
                )
                val cuerpo = resp.body()
                if (!resp.isSuccessful || cuerpo == null) {
                    errorEnvio = mensajeDeError(resp.errorBody()?.string()) ?: "No se pudo enviar el pago. ${motivoFallo(resp.code())}"
                } else {
                    enviada = cuerpo
                    onRenovado()
                }
            } catch (e: Exception) {
                errorEnvio = "No se pudo enviar el pago. ${motivoFallo(null)}"
            } finally {
                procesando = false
            }
        }
    }

    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
        BotonVolver(onVolver)
        Spacer(Modifier.height(16.dp))
        SeccionHeader("Membresía", "Paga tu plan por transferencia")
        Spacer(Modifier.height(16.dp))

        if (pendiente != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Superficie,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Pago en revisión", color = PaletaMovil.Texto, fontSize = 22.sp, fontFamily = FuenteTitulo, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(6.dp))
                    Text("Recepción confirmará tu transferencia y te avisaremos cuando la membresía esté activa.",
                        color = PaletaMovil.TextoSuave, fontSize = 13.sp, lineHeight = 18.sp)
                    Spacer(Modifier.height(10.dp))
                    FilaDato("Plan", pendiente.tipoMembresia.apiValor())
                    FilaDato("Monto", formatoMoneda(pendiente.monto, appConfig.currency))
                    pendiente.descuentoPorcentaje?.let { FilaDato("Descuento", "$it % por tu racha") }
                    FilaDato("Cuenta", "${pendiente.banco.apiValor()} ${pendiente.numeroCuenta.orEmpty()}")
                    FilaDato("Referencia", pendiente.referencia.apiValor())
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onVolver,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("Listo", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
        } else if (cargando) {
            Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
            }
        } else if (errorCarga != null) {
            EstadoVacio("No se pudo cargar", errorCarga!!)
            TextButton(onClick = { intentoCarga++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Reintentar", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        } else if (tipos == null) {
            EstadoVacio("Planes", "No se han cargado los planes. Vuelve atrás y desliza para reintentar.")
        } else if (tipos.isEmpty()) {
            EstadoVacio("Sin planes", "No hay planes de membresía disponibles.")
        } else if (cuentas.isEmpty()) {
            EstadoVacio("Pago en recepción", "El gimnasio aún no publicó cuentas para transferencias. Puedes pagar tu membresía en recepción.")
        } else {
            ultimaRechazada?.let { rechazo ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = PaletaMovil.ErrorFondo,
                    border = BorderStroke(1.dp, PaletaMovil.Error.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Tu último pago (ref. ${rechazo.referencia.orEmpty()}) no se confirmó: ${rechazo.motivoRechazo.orEmpty()}",
                        color = PaletaMovil.Error, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(12.dp))
                }
                Spacer(Modifier.height(12.dp))
            }

            Text("1. Elige tu plan", color = GrisTexto, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            descuentoRacha?.let { d ->
                Spacer(Modifier.height(6.dp))
                Text("Tu racha te da ${d.porcentaje ?: 0} % de descuento: transfiere el precio con descuento.",
                    color = PaletaMovil.Verde, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(10.dp))
            tipos.forEach { tipo ->
                val sel = seleccionId == tipo.id
                Surface(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                        .clickable(role = Role.RadioButton) { seleccionId = tipo.id; errorEnvio = null },
                    shape = RoundedCornerShape(16.dp),
                    color = if (sel) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Superficie,
                    border = BorderStroke(1.dp, if (sel) MaterialTheme.colorScheme.primary else BordeSutil)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(tipo.nombre.apiValor(), color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                                Text("${tipo.duracionDias ?: 0} días", color = GrisTexto, fontSize = 12.sp)
                            }
                            val precioFinal = precioConDescuento(tipo.precio, descuentoRacha?.porcentaje) ?: 0.0
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    formatoMoneda(precioFinal, appConfig.currency),
                                    color = PaletaMovil.Texto,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Black
                                )
                                if (descuentoRacha != null && tipo.precio != null && precioFinal < tipo.precio) {
                                    Text(
                                        formatoMoneda(tipo.precio, appConfig.currency),
                                        color = GrisTexto,
                                        fontSize = 12.sp,
                                        textDecoration = androidx.compose.ui.text.style.TextDecoration.LineThrough
                                    )
                                }
                            }
                        }
                        if (sel) {
                            val beneficios = tipo.beneficios.orEmpty().lines().map { it.trim() }.filter { it.isNotBlank() }
                            if (beneficios.isNotEmpty()) beneficios.forEach { beneficio ->
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                                    Text("✓", color = PaletaMovil.Verde, fontSize = 13.sp)
                                    Text(beneficio, color = PaletaMovil.TextoSuave, fontSize = 12.sp, lineHeight = 17.sp)
                                }
                            } else Text("Aún no hay beneficios descritos para este plan.", color = GrisTexto, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(8.dp))
            Text("2. Transfiere a una de estas cuentas", color = GrisTexto, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            cuentas.forEach { cuenta ->
                val activa = cuentaId == cuenta.id
                Surface(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .clickable(role = Role.RadioButton) { cuentaId = cuenta.id; errorEnvio = null },
                    shape = RoundedCornerShape(14.dp),
                    color = if (activa) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f) else Superficie,
                    border = BorderStroke(1.dp, if (activa) MaterialTheme.colorScheme.primary else BordeSutil)
                ) {
                    Column {
                    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${cuenta.banco.apiValor()} · ${cuenta.tipoCuenta.apiValor()} · ${cuenta.moneda.apiValor()}",
                                color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Text(cuenta.numeroCuenta.apiValor(), color = PaletaMovil.Texto, fontSize = 16.sp,
                                fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                            Text(cuenta.titular.apiValor(), color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
                        }
                        TextButton(onClick = {
                            portapapeles.setText(androidx.compose.ui.text.AnnotatedString(cuenta.numeroCuenta.orEmpty()))
                            copiado = cuenta.id
                            cuentaId = cuenta.id
                        }) {
                            Text(if (copiado == cuenta.id) "Copiado" else "Copiar", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                    enlaceDePago(cuenta)?.let { enlace ->
                        TextButton(
                            onClick = {
                                cuentaId = cuenta.id
                                // Sin navegador no hay quien lo abra.
                                try { navegador.openUri(enlace) } catch (_: Exception) { errorEnvio = "No se pudo abrir la página de pago." }
                            },
                            modifier = Modifier.padding(start = 6.dp, bottom = 4.dp).heightIn(min = 48.dp)
                        ) { Text("Pagar con tarjeta", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) }
                    }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            Spacer(Modifier.height(8.dp))
            Text("3. Escribe la referencia del comprobante", color = GrisTexto, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = referencia,
                onValueChange = { referencia = it.take(40); errorEnvio = null },
                singleLine = true,
                label = { Text("Número de referencia", color = PaletaMovil.TextoSecundario) },
                textStyle = androidx.compose.ui.text.TextStyle(color = PaletaMovil.Texto, fontSize = 15.sp),
                shape = RoundedCornerShape(14.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = BordeSutil,
                    focusedTextColor = PaletaMovil.Texto,
                    unfocusedTextColor = PaletaMovil.Texto,
                    cursorColor = MaterialTheme.colorScheme.primary,
                    focusedContainerColor = Superficie,
                    unfocusedContainerColor = Superficie
                ),
                modifier = Modifier.fillMaxWidth()
            )

            errorEnvio?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = PaletaMovil.Error, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { enviar() },
                enabled = !procesando && seleccionId != null && cuentaId != null && referencia.trim().length >= 3,
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    disabledContainerColor = BordeSutil
                ),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (procesando) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Text(if (procesando) "Enviando" else "Ya transferí, enviar comprobante", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(8.dp))
            Text("Tu membresía se activa cuando recepción confirma el pago en el banco.",
                color = PaletaMovil.TextoSecundario, fontSize = 12.sp, lineHeight = 17.sp)
        }
    }
}

// ─── Tienda / Productos ──────────────────────────────────────────────────────


@Composable
internal fun ProductoImagen(imagenUrl: String?, modifier: Modifier = Modifier) {
    var bitmap by remember(imagenUrl) { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    LaunchedEffect(imagenUrl) {
        bitmap = withContext(Dispatchers.IO) { cargarImagenConfiguracion(imagenUrl)?.asImageBitmap() }
    }
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        val img = bitmap
        if (img != null) {
            Image(
                bitmap = img,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                Icons.Rounded.ShoppingCart,
                contentDescription = null,
                tint = GrisTexto,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}

@Composable
private fun ProductosUsuario(
    productos: List<ProductoCatalogoResponse>?,
    recarga: Int,
    esperando: Boolean,
    sinDato: String,
    appConfig: AppConfigResponse,
    onActualizado: (List<ProductoCatalogoResponse>) -> Unit,
    onVolver: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val acento = MaterialTheme.colorScheme.primary
    var mensaje by remember { mutableStateOf<String?>(null) }
    var consulta by rememberSaveable { mutableStateOf("") }
    val carrito = remember { mutableStateListOf<Pair<ProductoCatalogoResponse, Int>>() }
    var enviando by remember { mutableStateOf(false) }
    var pedidoNuevo by remember { mutableStateOf<PedidoResponse?>(null) }
    var pedidos by remember { mutableStateOf<List<PedidoResponse>>(emptyList()) }
    val tasa = (appConfig.taxRate?.toDoubleOrNull() ?: 0.0) / 100.0

    suspend fun cargarPedidos() {
        try {
            val r = RetrofitClient.apiService.misPedidos()
            val cuerpo = r.body()
            if (r.isSuccessful && cuerpo != null) pedidos = cuerpo
            else mensaje = "No se pudieron cargar tus pedidos. ${motivoFallo(r.code())}"
        } catch (e: Exception) { mensaje = "No se pudieron cargar tus pedidos. ${motivoFallo(null)}" }
    }
    LaunchedEffect(recarga, esperando) { if (!esperando) { mensaje = null; cargarPedidos() } }

    fun cantidadEn(p: ProductoCatalogoResponse) = carrito.firstOrNull { it.first.id == p.id }?.second ?: 0
    fun cambiar(p: ProductoCatalogoResponse, delta: Int) {
        val i = carrito.indexOfFirst { it.first.id == p.id }
        val nueva = ((if (i >= 0) carrito[i].second else 0) + delta).coerceIn(0, p.stock ?: 0)
        when {
            i < 0 && nueva > 0 -> carrito.add(p to nueva)
            i >= 0 && nueva == 0 -> carrito.removeAt(i)
            i >= 0 -> carrito[i] = p to nueva
        }
        mensaje = null
    }

    fun generarCodigo(metodo: String, referencia: String?) {
        enviando = true; mensaje = null
        scope.launch {
            try {
                val pedido = PedidoSocioRequest(
                    metodoPago = metodo,
                    referenciaPago = referencia,
                    detalles = carrito.mapNotNull { (p, n) -> p.id?.let { CompraProductoAppRequest(it, n) } }
                )
                val resp = enviarSinRepetir(context, pedido) { clave -> RetrofitClient.apiService.crearPedido(clave, pedido) }
                val cuerpo = resp.body()
                if (!resp.isSuccessful || cuerpo == null) {
                    mensaje = mensajeDeError(resp.errorBody()?.string()) ?: "No se pudo generar el pedido (${resp.code()})."
                } else {
                    pedidoNuevo = cuerpo
                    carrito.clear()
                    // El pedido ya existe: si refrescar el stock falla, no se muestra como error del pedido.
                    runCatching { RetrofitClient.apiService.listarProductosCatalogo() }.getOrNull()
                        ?.let { catalogo -> catalogo.body()?.takeIf { catalogo.isSuccessful }?.let(onActualizado) }
                    cargarPedidos()
                }
            } catch (e: Exception) {
                mensaje = "No hubo respuesta. Tu carrito sigue aquí: puedes intentarlo de nuevo sin que se duplique el pedido."
            } finally { enviando = false }
        }
    }

    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
        BotonVolver(onVolver)
        Spacer(Modifier.height(16.dp))
        SeccionHeader("Productos del gym", "Arma tu carrito y paga en recepción")
        Spacer(Modifier.height(16.dp))

        pedidoNuevo?.let {
            TarjetaPedido(it, appConfig.currency, acento, destacado = true)
            Spacer(Modifier.height(16.dp))
        }
        mensaje?.let {
            Text(it, color = acento, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
        }

        if (productos == null) {
            EstadoVacio("Productos", sinDato)
        } else if (productos.isEmpty()) {
            EstadoVacio("Sin productos", "Aún no hay productos disponibles en tu sucursal.")
        } else {
            CampoBusqueda(consulta, { consulta = it }, "Busca: proteína, agua, shaker…", acento)
            Spacer(Modifier.height(12.dp))
            val visibles = filtrarProductos(productos, consulta)
            if (visibles.isEmpty()) {
                Text("Ningún producto coincide con «$consulta».", color = GrisTexto, fontSize = 13.sp)
            } else {
                CuadriculaProductos(
                    productos = visibles,
                    moneda = appConfig.currency,
                    acento = acento,
                    textoAccion = { if (cantidadEn(it) > 0) "Agregar otro" else "Al carrito" },
                    cantidadEn = ::cantidadEn
                ) { cambiar(it, 1) }
            }
        }

        // El carrito va debajo de los productos: arriba los empujaba justo al tocar "Al carrito".
        if (carrito.isNotEmpty()) {
            Spacer(Modifier.height(18.dp))
            CarritoSocio(carrito.toList(), appConfig.currency, tasa, acento, enviando, ::cambiar, ::generarCodigo)
        }

        val anteriores = pedidos.filter { it.codigoPedido != pedidoNuevo?.codigoPedido }
        if (anteriores.isNotEmpty()) {
            Spacer(Modifier.height(22.dp))
            Text("Mis pedidos", color = PaletaMovil.Texto, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            anteriores.take(10).forEach {
                TarjetaPedido(it, appConfig.currency, acento)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

// ─── Barra de navegación ──────────────────────────────────────────────────
@Composable
internal fun TabQrAsistencia(appConfig: AppConfigResponse) {
    val scope = rememberCoroutineScope()
    var tokenEscaneado by rememberSaveable { mutableStateOf("") }
    var validando by remember { mutableStateOf(false) }
    var errorQr by remember { mutableStateOf<String?>(null) }
    var mensajeQr by remember { mutableStateOf<String?>(null) }
    var validacion by remember { mutableStateOf<AsistenciaQrValidationResponse?>(null) }
    var ultimoTokenEnviado by rememberSaveable { mutableStateOf("") }
    var intentoEscaneo by remember { mutableStateOf(0) }
    var conCamara by remember { mutableStateOf(false) }

    fun validarTokenQrWeb(token: String) {
        val tokenLimpio = token.trim()

        if (tokenLimpio.isBlank()) {
            errorQr = "Primero escanea el QR del gimnasio."
            return
        }

        if (!tokenLimpio.startsWith("GIMNASIO_VALIDACION_WEB|")) {
            validacion = null
            mensajeQr = null
            errorQr = "Ese código no es el del gimnasio. Escanea el que aparece en la pantalla de recepción o de la puerta."
            ultimoTokenEnviado = ""
            return
        }

        if (validando || ultimoTokenEnviado == tokenLimpio) return

        validando = true
        errorQr = null
        mensajeQr = "Validando asistencia..."
        ultimoTokenEnviado = tokenLimpio

        scope.launch {
            try {
                val respuesta = RetrofitClient.apiService.validarQrWeb(AsistenciaQrRequest(tokenLimpio))
                val cuerpo = respuesta.body()

                if (!respuesta.isSuccessful || cuerpo == null) {
                    val detalleError = mensajeDeError(respuesta.errorBody()?.string())
                    errorQr = detalleError ?: "No se pudo validar la asistencia (${respuesta.code()})."
                    mensajeQr = null
                    ultimoTokenEnviado = ""
                } else {
                    validacion = cuerpo
                    errorQr = null
                    if (cuerpo.estado == "Permitido") {
                        mensajeQr = cuerpo.mensaje?.takeIf { it.isNotBlank() } ?: "Asistencia validada"
                    } else {
                        errorQr = cuerpo.mensaje?.takeIf { it.isNotBlank() } ?: cuerpo.estado ?: "Acceso no permitido"
                        mensajeQr = null
                    }
                }
            } catch (e: Exception) {
                errorQr = motivoFallo(null)
                mensajeQr = null
                ultimoTokenEnviado = ""
            } finally {
                validando = false
            }
        }
    }

    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
        SeccionHeader("Registrar entrada", appConfig.nombreVisibleApp())
        Spacer(Modifier.height(16.dp))

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Superficie,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.34f))
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Escanea el QR del gimnasio",
                    color = PaletaMovil.Texto,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Apunta la cámara al código de la pantalla de recepción o de la puerta. Tu entrada queda registrada y, si es una puerta, se abre.",
                    color = GrisTexto,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(20.dp))

                QrScannerCamera(
                    buscando = tokenEscaneado.isBlank(),
                    activo = !validando && validacion == null,
                    intento = intentoEscaneo,
                    onCamara = { conCamara = it },
                    onTokenDetectado = { token ->
                        val tokenLimpio = token.trim()
                        tokenEscaneado = tokenLimpio
                        validacion = null
                        errorQr = null
                        mensajeQr = "QR detectado. Validando asistencia..."
                        validarTokenQrWeb(tokenLimpio)
                    }
                )

                Spacer(Modifier.height(16.dp))

                if (tokenEscaneado.isNotBlank()) FilaDato("Código leído", "QR del gimnasio")

                validacion?.let { respuesta ->
                    Spacer(Modifier.height(10.dp))
                    FilaDato("Socio", respuesta.socio.apiValor())
                    FilaDato("Membresía", nombreDePlan(respuesta.tipoMembresia ?: respuesta.membresia) ?: "—")
                    FilaDato("Hora de entrada", horaMovil(respuesta.fechaHora))
                }

                // Verde solo si la API confirma acceso permitido; ámbar si entró sin membresía activa.
                val accesoPermitido = validacion?.estado.equals("Permitido", ignoreCase = true)
                val colorResultado = when {
                    validacion == null -> MaterialTheme.colorScheme.primary
                    accesoPermitido -> VerdeEstado
                    else -> AmbarEstado
                }
                mensajeQr?.let { mensaje ->
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colorResultado.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, colorResultado.copy(alpha = 0.4f))
                    ) {
                        Text(
                            mensaje,
                            color = colorResultado,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().padding(14.dp)
                        )
                    }
                }

                errorQr?.let { error ->
                    Spacer(Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = tinteAcento(),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                    ) {
                        Text(
                            error,
                            color = MaterialTheme.colorScheme.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.fillMaxWidth().padding(14.dp)
                        )
                    }
                }

                // Sin cámara no hay nada que esperar ni que volver a escanear.
                if (conCamara || tokenEscaneado.isNotBlank()) {
                    Spacer(Modifier.height(18.dp))

                    Button(
                        onClick = {
                            val token = tokenEscaneado.trim()
                            validarTokenQrWeb(token)
                        },
                        enabled = !validando && validacion == null && tokenEscaneado.isNotBlank(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (validando) {
                            CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(10.dp))
                        }
                        Text(
                            when {
                                validando -> "Validando asistencia"
                                tokenEscaneado.isBlank() -> "Esperando QR"
                                else -> "Reintentar validación"
                            },
                            color = PaletaMovil.Texto,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    TextButton(
                        onClick = {
                            tokenEscaneado = ""
                            validacion = null
                            mensajeQr = null
                            errorQr = null
                            ultimoTokenEnviado = ""
                            intentoEscaneo++
                        },
                        enabled = !validando,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Escanear otro QR", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun QrScannerCamera(
    buscando: Boolean,
    activo: Boolean,
    intento: Int,
    onCamara: (Boolean) -> Unit,
    onTokenDetectado: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val onTokenActualizado = rememberUpdatedState(onTokenDetectado)
    val activoActualizado = rememberUpdatedState(activo)
    val mainExecutor = remember(context) { ContextCompat.getMainExecutor(context) }
    val ultimoToken = remember { AtomicReference("") }
    LaunchedEffect(intento) { ultimoToken.set("") }
    var tienePermiso by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val pedirPermiso = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        tienePermiso = concedido
    }
    // No hay cámara, o no abrió. «Reintentar» vuelve a empezar.
    var noAbrio by remember { mutableStateOf(false) }
    var aperturas by remember { mutableStateOf(0) }
    LaunchedEffect(tienePermiso, noAbrio) { onCamara(tienePermiso && !noAbrio) }
    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    LaunchedEffect(Unit) {
        if (!tienePermiso) {
            pedirPermiso.launch(Manifest.permission.CAMERA)
        }
    }

    DisposableEffect(tienePermiso, lifecycleOwner, aperturas) {
        if (!tienePermiso) {
            onDispose { }
        } else if (!hayCamara(context)) {
            // Sin cámara no se arranca CameraX: se quedaría con esa lista vacía hasta cerrar la app.
            noAbrio = true
            onDispose { }
        } else {
            val cameraExecutor = Executors.newSingleThreadExecutor()
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            // Si el socio cambia de pestaña antes de que la cámara termine de abrir, no se
            // debe enlazar después: quedaba encendida (y escaneando) fuera de la pantalla.
            val descartado = AtomicBoolean(false)
            // Un teléfono puede bloquear la cámara, y desbloquearla al volver a la app: CameraX la abre sola.
            var estadoCamara: LiveData<CameraState>? = null
            val alCambiar = Observer<CameraState> {
                if (it.error?.type == CameraState.ErrorType.CRITICAL) noAbrio = true
                else if (it.type == CameraState.Type.OPEN) noAbrio = false
            }

            fun abrir() {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.setSurfaceProvider(previewView.surfaceProvider)
                }
                val analyzer = ImageAnalysis.Builder()
                    .setResolutionSelector(
                        ResolutionSelector.Builder()
                            .setResolutionStrategy(
                                ResolutionStrategy(CameraSize(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER)
                            )
                            .build()
                    )
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { imageAnalysis ->
                        imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                            try {
                                if (!activoActualizado.value) return@setAnalyzer
                                val texto = decodificarQr(imageProxy)?.trim().orEmpty()
                                if (texto.isNotBlank() && ultimoToken.getAndSet(texto) != texto) {
                                    mainExecutor.execute { onTokenActualizado.value(texto) }
                                }
                            } finally {
                                imageProxy.close()
                            }
                        }
                    }

                cameraProvider.unbindAll()
                // Hay tabletas que solo tienen la de adelante.
                val trasera = cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                val camara = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    if (trasera) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA,
                    preview,
                    analyzer
                )
                estadoCamara = camara.cameraInfo.cameraState.also { it.observe(lifecycleOwner, alCambiar) }
            }

            val listener = Runnable {
                if (descartado.get()) return@Runnable
                try {
                    abrir()
                } catch (e: Exception) {
                    Log.w("QrScannerCamera", "No se pudo abrir la cámara", e)
                    noAbrio = true
                }
            }

            cameraProviderFuture.addListener(listener, mainExecutor)

            onDispose {
                descartado.set(true)
                estadoCamara?.removeObserver(alCambiar)
                // Si CameraX no arrancó, get() lanza el mismo fallo y no hay nada que soltar.
                if (cameraProviderFuture.isDone) {
                    runCatching { cameraProviderFuture.get().unbindAll() }
                }
                cameraExecutor.shutdown()
            }
        }
    }

    if (!tienePermiso) {
        AvisoDeCamara("Permiso de cámara", "Autoriza la cámara para escanear el QR del gimnasio.", "Permitir cámara") {
            pedirPermiso.launch(Manifest.permission.CAMERA)
        }
    } else if (noAbrio) {
        AvisoDeCamara("No se pudo abrir la cámara", "Pide en recepción que registren tu entrada.", "Reintentar") {
            noAbrio = false
            aperturas++
        }
    } else {
        AndroidView(
            factory = { previewView },
            modifier = Modifier
                .fillMaxWidth()
                .height(320.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color.Black)
        )
        if (buscando) {
            Spacer(Modifier.height(16.dp))
            EstadoVacio("Buscando el código…", "Coloca el QR del gimnasio dentro del recuadro.")
        }
    }
}

@Composable
private fun AvisoDeCamara(titulo: String, detalle: String, boton: String, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        EstadoVacio(titulo, detalle)
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onClick,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            shape = RoundedCornerShape(12.dp)
        ) {
            Text(boton, color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
        }
    }
}

/** Las que el teléfono tiene en este momento: falla si su servicio de cámara no responde. */
private fun hayCamara(context: Context): Boolean =
    runCatching { context.getSystemService(CameraManager::class.java).cameraIdList.isNotEmpty() }.getOrDefault(false)

private fun decodificarQr(imageProxy: ImageProxy): String? {
    val ancho = imageProxy.width
    val alto = imageProxy.height
    val planoY = imageProxy.planes.firstOrNull() ?: return null
    val buffer = planoY.buffer.duplicate()
    val inicio = buffer.position()
    val rowStride = planoY.rowStride
    val pixelStride = planoY.pixelStride
    if (ancho <= 0 || alto <= 0 || rowStride <= 0 || pixelStride <= 0 ||
        inicio.toLong() + (alto - 1L) * rowStride + (ancho - 1L) * pixelStride >= buffer.limit()
    ) return null

    val datos = ByteArray(ancho * alto)
    for (y in 0 until alto) {
        val fila = inicio + y * rowStride
        if (pixelStride == 1) {
            buffer.position(fila)
            buffer.get(datos, y * ancho, ancho)
        } else {
            for (x in 0 until ancho) datos[y * ancho + x] = buffer.get(fila + x * pixelStride)
        }
    }

    val frame = rotarLuminancia(datos, ancho, alto, imageProxy.imageInfo.rotationDegrees)
    val source = PlanarYUVLuminanceSource(frame.datos, frame.ancho, frame.alto, 0, 0, frame.ancho, frame.alto, false)
    return try {
        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: ReaderException) {
        null
    }
}

// ─── Componentes reutilizables ─────────────────────────────────────────────
@Composable
private fun FilaDato(titulo: String, valor: String, etiqueta: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(titulo, color = GrisTexto, fontSize = 12.sp)
            Text(valor, color = PaletaMovil.Texto, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        etiqueta?.let {
            Surface(
                shape = RoundedCornerShape(6.dp),
                color = PaletaMovil.Campo
            ) {
                Text(it, color = GrisTexto, fontSize = 10.sp, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
            }
        }
    }
    HorizontalDivider(color = BordeSutil, thickness = 0.5.dp)
}

@Composable
private fun ItemEjercicio(
    ejercicio: EjercicioSocio,
    onOpen: () -> Unit,
    onToggleCompletion: (() -> Unit)? = null
) {
    val interaccion = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 7.dp)
            .escalaAlPresionar(interaccion)
            .clip(RoundedCornerShape(16.dp))
            .background(if (ejercicio.completado) PaletaMovil.VerdeFondo else SuperficieOscura)
            .clickable(interactionSource = interaccion, indication = null, role = Role.Button, onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(
                    if (ejercicio.completado) VerdeEstado.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Text(
                if (ejercicio.completado) "✓" else "▶",
                color = if (ejercicio.completado) VerdeEstado else MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Black,
                fontSize = 13.sp
            )
        }
        Spacer(Modifier.width(11.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(ejercicio.nombre, color = PaletaMovil.Texto, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(ejercicio.detalle, color = GrisTexto, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (ejercicio.zona.isNotBlank()) {
            // Neutro: el acento encima del verde de «hecho» chocaba.
            Surface(shape = RoundedCornerShape(8.dp), color = PaletaMovil.Campo) {
                Text(ejercicio.zona, color = PaletaMovil.TextoSecundario, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (onToggleCompletion != null) {
            IconButton(onClick = onToggleCompletion, modifier = Modifier.size(48.dp)) {
                Text(
                    if (ejercicio.completado) "✓" else "○",
                    color = if (ejercicio.completado) VerdeEstado else GrisTexto,
                    fontSize = 23.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            Icon(Icons.Rounded.ChevronRight, contentDescription = "Ver demostración", tint = GrisTexto, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun Chip(texto: String, selected: Boolean, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.heightIn(min = 48.dp).clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else Superficie,
        border = if (!selected) BorderStroke(1.dp, BordeSutil) else null
    ) {
        Box(modifier = Modifier.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
            Text(texto, color = if (selected) MaterialTheme.colorScheme.onPrimary else PaletaMovil.Texto, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun BarraProgreso(progreso: Float) {
    Column {
        Row {
            Text("Progreso de la semana", color = GrisTexto, fontSize = 12.sp, modifier = Modifier.weight(1f))
            Text("${(progreso * 100).toInt()}%", color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Black)
        }
        Spacer(Modifier.height(6.dp))
        BarraAvance(progreso, MaterialTheme.colorScheme.primary, Modifier.height(5.dp), "Progreso de la semana")
    }
}

@Composable
private fun RingProgreso(progreso: Float, modifier: Modifier = Modifier) {
    val colorPrincipal = MaterialTheme.colorScheme.primary
    val pista = PaletaMovil.Borde
    val reducir = movimientoReducido()
    var meta by remember { mutableFloatStateOf(if (reducir) progreso else 0f) }
    LaunchedEffect(progreso) { meta = progreso }
    val avance by animateFloatAsState(meta, tween(if (reducir) 0 else 600), label = "anillo")
    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawArc(pista, -90f, 360f, false, style = Stroke(8f, cap = StrokeCap.Round))
            drawArc(colorPrincipal, -90f, 360f * avance, false, style = Stroke(8f, cap = StrokeCap.Round))
        }
        Text("${(progreso * 100).toInt()}%", color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
private fun TabPerfilCredencial(
    nombre: String,
    correo: String,
    telefono: String,
    direccion: String,
    rol: String,
    estado: String,
    membresia: String,
    vencimiento: String,
    entrenador: String,
    ejercicios: String,
    sucursal: String,
    fotoUrl: String? = null,
    appConfig: AppConfigResponse,
    mensajeFoto: String? = null,
    subiendoFoto: Boolean = false,
    onEditarContacto: () -> Unit = {},
    onCerrarSesion: () -> Unit = {},
    onCambiarFoto: () -> Unit = {},
    altoMinimo: androidx.compose.ui.unit.Dp = 0.dp
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        CredencialSistemaCard(
            nombre = nombre,
            correo = correo,
            bloqueTitulo = "Membresía",
            bloqueValor = membresia,
            sucursal = sucursal,
            permisos = estado.ifBlank { "Socio" },
            detalles = listOf(
                "Teléfono" to telefono,
                "Dirección" to direccion,
                "Rol" to rolLegible(rol).ifBlank { "Socio" },

                "Vencimiento" to vencimiento,
                "Entrenador" to entrenador,
                "Ejercicios asignados" to ejercicios
            ),
            onCambiarFoto = onCambiarFoto,
            subiendoFoto = subiendoFoto,
            fotoUrl = fotoUrl,
            appConfig = appConfig,
            modifier = Modifier.fillMaxWidth(),
            altoMinimo = altoMinimo,
            // HU-37: el socio cambia su correo, teléfono o dirección sin pasar por recepción.
            acciones = {
                mensajeFoto?.let { Text(it, color = PaletaMovil.TextoSuave, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                AccionesPerfil("Editar mis datos de contacto", onEditarContacto, onCerrarSesion)
            }
        )
    }
}

// ─── HU-37: mis datos de contacto ──────────────────────────────────────────
@Composable
private fun EditarContactoUsuario(
    perfil: PerfilActualResponse?,
    onGuardado: (ContactoSocioRequest) -> Unit,
    onCorreoCambiado: () -> Unit,
    onVolver: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var correo by rememberSaveable { mutableStateOf(perfil?.email.orEmpty()) }
    var telefono by rememberSaveable { mutableStateOf(perfil?.telefono.orEmpty()) }
    var direccion by rememberSaveable { mutableStateOf(perfil?.direccion.orEmpty()) }
    // Sin rememberSaveable: la contraseña no debe quedar en el estado guardado de la actividad.
    var passwordActual by remember { mutableStateOf("") }
    var guardando by remember { mutableStateOf(false) }
    var mensaje by remember { mutableStateOf<String?>(null) }

    fun guardar() {
        if (guardando) return
        val datos = when (val resultado = validarContactoSocio(correo, telefono, direccion)) {
            is ResultadoContacto.Invalido -> { mensaje = resultado.mensaje; return }
            is ResultadoContacto.Valido -> resultado.request
        }
        val contacto = when (val resultado = conPasswordActual(datos, perfil?.email, passwordActual)) {
            is ResultadoContacto.Invalido -> { mensaje = resultado.mensaje; return }
            is ResultadoContacto.Valido -> resultado.request
        }
        guardando = true
        mensaje = null
        scope.launch {
            try {
                val respuesta = RetrofitClient.apiService.actualizarMiContacto(contacto)
                if (!respuesta.isSuccessful) {
                    mensaje = mensajeDeError(respuesta.errorBody()?.string())
                        ?: "No se pudieron guardar tus datos (${respuesta.code()})."
                    return@launch
                }
                if (cambiaElCorreo(perfil?.email, contacto.email)) {
                    // La API cerró las sesiones del correo anterior: se vuelve a entrar con el nuevo.
                    android.widget.Toast.makeText(
                        context,
                        "Correo actualizado. Inicia sesión con ${contacto.email}.",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                    onCorreoCambiado()
                } else {
                    android.widget.Toast.makeText(context, "Datos de contacto actualizados.", android.widget.Toast.LENGTH_SHORT).show()
                    onGuardado(contacto)
                }
            } catch (e: Exception) {
                mensaje = motivoFallo(null)
            } finally {
                guardando = false
            }
        }
    }

    val colores = OutlinedTextFieldDefaults.colors(
        focusedTextColor = PaletaMovil.Texto, unfocusedTextColor = PaletaMovil.Texto,
        focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = BordeSutil,
        focusedLabelColor = MaterialTheme.colorScheme.primary, unfocusedLabelColor = GrisTexto,
        cursorColor = MaterialTheme.colorScheme.primary
    )

    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
        BotonVolver(onVolver)
        Spacer(Modifier.height(16.dp))
        SeccionHeader("Mis datos", "Correo, teléfono y dirección")
        Spacer(Modifier.height(16.dp))
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Superficie,
            border = BorderStroke(1.dp, BordeSutil)
        ) {
            Column(Modifier.padding(18.dp)) {
                OutlinedTextField(
                    value = correo,
                    onValueChange = { correo = it },
                    label = { Text("Correo electrónico") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Email
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    colors = colores
                )
                if (cambiaElCorreo(perfil?.email, correo.trim())) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = passwordActual,
                        onValueChange = { passwordActual = it },
                        label = { Text("Contraseña actual") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Password
                        ),
                        modifier = Modifier.fillMaxWidth(),
                        colors = colores
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = telefono,
                    onValueChange = { telefono = it },
                    label = { Text("Teléfono") },
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone
                    ),
                    modifier = Modifier.fillMaxWidth(),
                    colors = colores
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = direccion,
                    onValueChange = { direccion = it },
                    label = { Text("Dirección") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                    colors = colores
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Si cambias el correo tendrás que volver a iniciar sesión con el nuevo. " +
                        "Para corregir tu nombre o cédula, acércate a recepción.",
                    color = GrisTexto,
                    fontSize = 12.sp
                )
                mensaje?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { guardar() },
                    enabled = !guardando,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (guardando) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                    }
                    Text(if (guardando) "Guardando" else "Guardar cambios", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}
