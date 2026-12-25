package com.saasgym.app.ui.screen

import com.saasgym.app.network.SessionStore
import com.saasgym.app.ui.theme.AzulSaasGym
import com.saasgym.app.ui.theme.FuenteTitulo
import android.app.DatePickerDialog
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.saasgym.app.util.fechaHoraLegible
import com.saasgym.app.util.comprimirParaPerfil
import com.saasgym.app.R
import com.saasgym.app.network.*
import com.saasgym.app.ui.components.escalaAlPresionar
import java.util.Calendar

// ─── Paleta ─────────────────────────────────────────────────────────────────
// La misma del socio (PaletaMovil, en ComponentesMovil): antes el entrenador tenía la suya y se
// notaba que eran dos apps distintas.
private val ENT_BG: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Fondo
private val ENT_CARD: Color @Composable @ReadOnlyComposable get() = PaletaMovil.TarjetaOscura
private val ENT_CARD2: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Campo
private val ENT_BORDE: Color @Composable @ReadOnlyComposable get() = PaletaMovil.Borde
private val ENT_GRIS: Color @Composable @ReadOnlyComposable get() = PaletaMovil.TextoSecundario
private val ENT_GRIS2: Color @Composable @ReadOnlyComposable get() = PaletaMovil.TextoSecundario

// ─── Helpers color API ───────────────────────────────────────────────────────
private fun entHex(hex: String?, fb: Color): Color {
    val c = hex?.trim()?.removePrefix("#") ?: return fb
    if (!c.matches(Regex("[0-9a-fA-F]{6}"))) return fb
    return try { Color(("ff$c").toLong(16)) } catch (_: Exception) { fb }
}
private fun entDark(c: Color, p: Float): Color {
    val b = 1f - p.coerceIn(0f, 1f)
    return Color(c.red * b, c.green * b, c.blue * b, 1f)
}
private data class EntAp(val accent: Color, val hover: Color, val soft: Color) {
    companion object {
        fun desde(cfg: AppConfigResponse): EntAp {
            val a = entHex(cfg.accentColor, AzulSaasGym)
            return EntAp(a, entHex(cfg.accentHoverColor, entDark(a, .22f)), entHex(cfg.accentSoftColor, entDark(a, .66f)))
        }
    }
}

// ─── Helpers fecha — sin java.time (compatible con minSdk 24) ────────────────
private fun calHoy(): Calendar = Calendar.getInstance()
private fun calToIso(cal: Calendar): String =
    "%04d-%02d-%02d".format(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
private fun calMas(dias: Int): String {
    val c = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, dias) }
    return calToIso(c)
}
private fun isoADisplay(iso: String): String {
    val p = iso.split("-")
    if (p.size != 3) return iso
    return "${p[2]}/${p[1]}/${p[0]}"
}
private fun isoACal(iso: String): Calendar {
    val p = iso.split("-").map { it.toIntOrNull() ?: 0 }
    return Calendar.getInstance().apply {
        set(p.getOrElse(0) { 2024 }, (p.getOrElse(1) { 1 }) - 1, p.getOrElse(2) { 1 })
    }
}

/** Nombre visible de cada carga, para el aviso de "No se pudo actualizar: …". */
private val SECCIONES_ENTRENADOR = mapOf(-1 to "Tus datos", 0 to "Inicio", 1 to "Socios", 3 to "Rutinas", 4 to "Perfil", 5 to "Biblioteca")

// ═══════════════════════════════════════════════════════════════════════════
//  PANTALLA PRINCIPAL ENTRENADOR
// ═══════════════════════════════════════════════════════════════════════════
@Composable
fun PantallaEntrenador(
    usuario: String = "Entrenador",
    appConfig: AppConfigResponse,
    onCerrarSesion: () -> Unit = {},
    onAbrirMensajes: () -> Unit = {},
    mensajesNoLeidos: Int = 0,
    /** La pestaña elegida en la barra de Mensajes; -1 si no se vino de ahí. */
    irA: Int = -1,
    onFue: () -> Unit = {}
) {
    var seccion     by rememberSaveable { mutableIntStateOf(0) }
    var subPantalla by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(irA) { if (irA >= 0) { seccion = irA; subPantalla = ""; onFue() } }
    var rutinaSeleccionada by remember { mutableStateOf<RutinaResumenResponse?>(null) }
    // Rutina nueva desde la ficha del socio: ya va con el socio y su objetivo físico.
    var socioParaRutina by rememberSaveable { mutableStateOf<String?>(null) }
    var objetivoParaRutina by rememberSaveable { mutableStateOf<String?>(null) }
    var generoParaRutina by rememberSaveable { mutableStateOf<String?>(null) }

    var dash      by remember { mutableStateOf<EntrenadorDashboardResponse?>(null) }
    // Null: la API todavía no lo confirmó. Vacío: confirmó que no hay.
    var clientes  by remember { mutableStateOf<List<EntrenadorClienteResponse>?>(null) }
    var perfil    by remember { mutableStateOf<EntrenadorPerfilResponse?>(null) }
    var rutinas   by remember { mutableStateOf<List<RutinaResumenResponse>?>(null) }
    val ejercicios = remember { mutableStateListOf<EjercicioCatalogoResponse>() }
    var cargando  by remember { mutableStateOf(true) }
    var cargadoUnaVez by remember { mutableStateOf(false) }
    var confirmarSalida by remember { mutableStateOf(false) }
    val erroresSeccion = remember { mutableStateMapOf<Int, String>() }
    val espera    = remember { EsperaPantalla() }
    var vuelta    by remember { mutableIntStateOf(0) }
    var jalado    by remember { mutableStateOf(false) }

    // El acento sale del tema: la paleta de la web ya ajustada para leerse en el modo del teléfono.
    val acentoTema = com.saasgym.app.ui.theme.LocalSaasGymAccent.current
    val suaveTema = com.saasgym.app.ui.theme.LocalSaasGymAccentSoft.current
    val ap = remember(acentoTema, suaveTema, appConfig.accentHoverColor) {
        EntAp(acentoTema, entHex(appConfig.accentHoverColor, entDark(acentoTema, .22f)), suaveTema)
    }

    // Después de guardar algo: la carga anterior ya no vale y se empieza otra.
    fun recargar() { vuelta++ }
    LaunchedEffect(vuelta) {
            cargando = true; erroresSeccion.clear()
            suspend fun <T> cargar(seccion: Int, llamada: suspend () -> retrofit2.Response<T>, aplicar: (T) -> Unit) {
                try {
                    // Cada sección espera 30 s como máximo: un pedido trabado no deja el panel cargando.
                    val r = kotlinx.coroutines.withTimeoutOrNull(30_000) { llamada() }
                    val cuerpo = r?.body()
                    if (r == null) erroresSeccion[seccion] = motivoFallo(null)
                    else if (!r.isSuccessful || cuerpo == null) erroresSeccion[seccion] = motivoFallo(r.code())
                    else aplicar(cuerpo)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) { erroresSeccion[seccion] = motivoFallo(null) }
            }
            // En paralelo y una sola vez: antes se recargaba TODO (con pantalla de carga) cada vez
            // que el entrenador tocaba una pestaña.
            try {
            val sinServidor = espera.esperar()
            if (sinServidor != null) erroresSeccion[-1] = sinServidor
            else coroutineScope {
                launch {
                    cargar(0, { RetrofitClient.apiService.obtenerDashboardEntrenador() }) { dash = it }
                    cargadoUnaVez = true
                }
                launch { cargar(1, { RetrofitClient.apiService.obtenerClientesEntrenador() }) { clientes = it } }
                launch { cargar(4, { RetrofitClient.apiService.obtenerPerfilEntrenador() }) { perfil = it } }
                launch { cargar(3, { RetrofitClient.apiService.listarRutinas() }) { rutinas = it } }
                launch { cargar(5, { RetrofitClient.apiService.listarEjercicios() }) { ejercicios.clear(); ejercicios.addAll(it) } }
            }
            } finally {
                cargando = false
                cargadoUnaVez = true
                jalado = false
            }
    }
    LaunchedEffect(espera.activando) { if (espera.activando) cargadoUnaVez = true }
    // Al cambiar de pestaña se refresca por debajo, sin pantalla de carga: así lo que cambie
    // desde la web (socios nuevos, rutinas editadas) aparece sin tener que reabrir la app.
    LaunchedEffect(seccion) { if (cargadoUnaVez && !cargando) recargar() }

    // Igual que en la pantalla del socio: atrás cierra el detalle y luego vuelve a Inicio.
    BackHandler(enabled = subPantalla == "detalle_rutina" || subPantalla == "horario" || (subPantalla.isEmpty() && seccion != 0)) {
        if (subPantalla.isNotEmpty()) subPantalla = "" else seccion = 0
    }

    if (confirmarSalida) {
        AlertDialog(
            onDismissRequest = { confirmarSalida = false },
            icon = { Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("¿Cerrar sesión?", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
            text = { Text("Tendrás que volver a ingresar tu correo y contraseña (o tu huella) para entrar.", color = ENT_GRIS) },
            confirmButton = {
                Button(
                    onClick = { confirmarSalida = false; onCerrarSesion() },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Cerrar sesión", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold) }
            },
            dismissButton = { TextButton(onClick = { confirmarSalida = false }) { Text("Cancelar", color = ENT_GRIS) } },
            containerColor = PaletaMovil.Campo,
            shape = RoundedCornerShape(16.dp)
        )
    }

    // El formulario de rutina ocupa la pantalla completa: es largo y sin barra inferior no se
    // abandona por un toque accidental. Pide confirmar si hay cambios.
    if (subPantalla == "crear_rutina" || subPantalla == "editar_rutina") {
        PantallaCrearRutina(
            rutinaInicial = if (subPantalla == "editar_rutina") rutinaSeleccionada else null,
            perfil     = perfil,
            clientes   = clientes.orEmpty(),
            ejercicios = ejercicios,
            ap         = ap,
            socioInicial = if (subPantalla == "crear_rutina") socioParaRutina else null,
            objetivoInicial = if (subPantalla == "crear_rutina") objetivoParaRutina else null,
            generoInicial = if (subPantalla == "crear_rutina") generoParaRutina else null,
            onVolver   = { socioParaRutina = null; objetivoParaRutina = null; generoParaRutina = null; subPantalla = if (subPantalla == "editar_rutina") "detalle_rutina" else "" },
            onGuardado = { socioParaRutina = null; objetivoParaRutina = null; generoParaRutina = null; subPantalla = ""; recargar() }
        )
        return
    }

    fun abrirRutina(rutina: RutinaResumenResponse) {
        rutinaSeleccionada = rutina
        subPantalla = "detalle_rutina"
    }

    // En Perfil la portada sube por detrás de la barra de estado; el resto la respeta, y también Perfil
    // cuando arriba va el aviso de que algo no cargó.
    val perfilABordes = cargadoUnaVez && seccion == 4 && subPantalla.isEmpty() && (erroresSeccion.isEmpty() || cargando) && !espera.activando
    val sinDato = if (cargando) CARGANDO else "—"
    if (perfilABordes) IconosClaros()
    Scaffold(
        containerColor = ENT_BG,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            BarraInferior(
                // Vender y «Crear rutina» se abren desde el inicio; crear, también desde Rutinas.
                items = itemsEntrenador(mensajesNoLeidos),
                seleccionado = if (seccion == 2) 0 else seccion,
                onSeleccionar = { destino ->
                    if (destino == 6) onAbrirMensajes() else { seccion = destino; subPantalla = "" }
                }
            )
        }
    ) { scaffoldPad ->
        Box(
            Modifier.fillMaxSize().background(ENT_BG),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(Modifier.fillMaxWidth().widthIn(max = 640.dp).fillMaxHeight().imePadding()
                .then(if (perfilABordes) Modifier else Modifier.statusBarsPadding())) {
                espera.lleva?.let { AvisoActivando(it) }
                if (cargadoUnaVez && !cargando && erroresSeccion.isNotEmpty()) {
                    AvisoCargaParcial(
                        secciones = erroresSeccion.keys.sorted().mapNotNull { SECCIONES_ENTRENADOR[it] },
                        motivo = erroresSeccion.values.first(),
                        onReintentar = { if (!cargando) recargar() }
                    )
                }
                // Las listas se deslizan para recargar; la venta y los formularios no.
                Recargable(
                    activo = cargadoUnaVez && subPantalla.isEmpty() && seccion != 2,
                    recargando = jalado,
                    onRecargar = { jalado = true; if (!cargando) recargar() },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    bajoLaBarra = perfilABordes,
                    contentAlignment = Alignment.TopStart
                ) {
                    CompositionLocalProvider(LocalAltoBarra provides scaffoldPad.calculateBottomPadding()) {
                        val rutinaAbierta = rutinaSeleccionada
                        when {
                            !cargadoUnaVez -> PantallaCargando("Preparando tu panel en ${appConfig.nombreVisibleApp()}…")
                            // El horario del gimnasio: el entrenador lo consulta, no lo edita.
                            subPantalla == "horario" -> Column(Modifier.fillMaxSize().desplazable()) {
                                HorarioGymUsuario(onVolver = { subPantalla = "" })
                            }
                            subPantalla == "detalle_rutina" && rutinaAbierta != null -> DetalleRutinaEntrenador(
                                rutinaAbierta, ap, { subPantalla = "" }, { subPantalla = "editar_rutina" }
                            )
                            else -> AparecePestana(seccion) { when (seccion) {
                                0 -> TabInicio(
                                    dash = dash,
                                    perfil = perfil,
                                    clientes = clientes?.size,
                                    sinDato = sinDato,
                                    recarga = vuelta,
                                    esperando = espera.activando,
                                    usuario = usuario,
                                    appConfig = appConfig,
                                    onCrearRutina = { subPantalla = "crear_rutina" },
                                    onIrA = { seccion = it },
                                    onAbrirRutina = ::abrirRutina,
                                    onHorario = { subPantalla = "horario" }
                                )
                                1 -> TabClientes(clientes, sinDato, ap) { socioId, o ->
                                    socioParaRutina = socioId
                                    objetivoParaRutina = textoObjetivoRutina(o)
                                    generoParaRutina = if (o.sexo == "FEMENINO") "Mujeres" else if (o.sexo == "MASCULINO") "Hombres" else null
                                    subPantalla = "crear_rutina"
                                }
                                2 -> TabVenderEntrenador(appConfig, ap.accent, vuelta, espera.activando)
                                3 -> TabRutinas(rutinas, sinDato, { subPantalla = "crear_rutina" }, ::abrirRutina)
                                4 -> TabPerfil(perfil, appConfig, ap, { confirmarSalida = true }, ::recargar, dash, clientes?.size, sinDato)
                            } }
                        }
                    }
                }
            }
        }
    }
}

/** Fila de rutina, igual en Inicio, en Rutinas y en la ficha del socio. */
@Composable
private fun FilaRutina(r: RutinaResumenResponse, onClick: (() -> Unit)? = null) {
    val ejercicios = r.ejercicios.orEmpty().size
    FilaTarjeta(
        titulo = r.nombre ?: r.objetivo ?: "Rutina sin nombre",
        detalle = listOfNotNull(
            r.socio?.takeIf { it.isNotBlank() } ?: if (r.esGlobal == true) "Todos los socios" else null,
            tipoLegible(r.tipoRutina),
            if (ejercicios == 1) "1 ejercicio" else "$ejercicios ejercicios"
        ).joinToString(" · "),
        onClick = onClick,
        inicio = { Icon(Icons.Rounded.FitnessCenter, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp)) },
        fin = if (r.esGlobal == true) {
            { Text("GLOBAL", color = MaterialTheme.colorScheme.primary, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
        } else null
    )
}

// ═══════════════════════════════════════════════════════════════════════════
//  TAB INICIO — misma estructura que el inicio del socio
// ═══════════════════════════════════════════════════════════════════════════
@Composable
private fun TabInicio(
    dash: EntrenadorDashboardResponse?,
    perfil: EntrenadorPerfilResponse?,
    clientes: Int?,
    sinDato: String,
    recarga: Int,
    esperando: Boolean,
    usuario: String,
    appConfig: AppConfigResponse,
    onCrearRutina: () -> Unit,
    onIrA: (Int) -> Unit,
    onAbrirRutina: (RutinaResumenResponse) -> Unit,
    onHorario: () -> Unit
) {
    val context = LocalContext.current
    val cuenta = remember { SessionStore.ultimaCuenta(context)?.usuarioId.orEmpty() }
    val deLaApi = listOfNotNull(perfil?.nombres?.trim(), perfil?.apellidos?.trim())
        .filter { it.isNotBlank() }
        .joinToString(" ")
    // Sin conexión se saluda con el nombre de la última vez.
    LaunchedEffect(deLaApi) { if (deLaApi.isNotBlank()) SessionStore.guardarNombre(context, cuenta, deLaApi) }
    val nombreCompleto = deLaApi.ifBlank { remember(cuenta) { SessionStore.nombre(context, cuenta) } ?: usuario.substringBefore('@') }
        .ifBlank { "Entrenador" }
    val nombreCorto = nombreCompleto.trim().split(Regex("\\s+")).firstOrNull().orEmpty().ifBlank { "Entrenador" }
    val recientes = dash?.rutinasRecientes.orEmpty()
    val socios = dash?.clientesAsignados ?: clientes
    val scroll = rememberScrollState()
    Column(
        Modifier.fillMaxSize().desplazable(scroll).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Hola, $nombreCorto", color = ENT_GRIS, fontSize = 14.sp)
                Text("Tu equipo de hoy", color = PaletaMovil.Texto, fontSize = 27.sp, lineHeight = 31.sp, letterSpacing = (-0.6).sp, fontWeight = FontWeight.Bold)
            }
            perfil?.let { EstadoBadge(if (it.activo == false) "Inactivo" else "Activo") }
        }
        PortadaMovil(
            imagen = recientes.firstNotNullOfOrNull { it.imagenUrl?.takeIf(String::isNotBlank) } ?: appConfig.fondoLogin,
            modifier = Modifier.fillMaxWidth().heightIn(min = 242.dp),
            desplazamiento = { scroll.value.toFloat() }
        ) {
            Surface(Modifier.align(Alignment.TopStart).padding(18.dp), color = Color.Black.copy(alpha = 0.35f), shape = CircleShape) {
                Text(
                    (perfil?.especialidad?.takeIf { it.isNotBlank() } ?: "Entrenador").uppercase(),
                    color = Color.White, fontSize = 10.sp, letterSpacing = 1.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                )
            }
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp).padding(top = altoEtiquetaPortada()), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(
                    when (socios) { null -> "Tus socios"; 0 -> "Aún sin socios"; 1 -> "1 socio a tu cargo"; else -> "$socios socios a tu cargo" },
                    color = PaletaMovil.Texto, fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, maxLines = 2
                )
                Text(
                    if (dash == null) sinDato
                    else if (recientes.isEmpty()) "Arma un plan y aparecerá en la app de tu socio."
                    else "${dash?.rutinasCreadas ?: recientes.size} rutinas creadas · ${dash?.evaluacionesPendientes ?: 0} pendientes",
                    color = Color(0xFFDEDEE3), fontSize = 13.sp
                )
                val press = remember { MutableInteractionSource() }
                Button(
                    onClick = onCrearRutina, interactionSource = press,
                    modifier = Modifier.heightIn(min = 48.dp).escalaAlPresionar(press), shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(containerColor = PaletaMovil.Texto, contentColor = Color(0xFF17171B))
                ) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Crear rutina", fontWeight = FontWeight.SemiBold)
                    Icon(Icons.Rounded.ChevronRight, null, Modifier.padding(start = 6.dp).size(18.dp))
                }
            }
        }
        ResumenMetricas(listOf(
            "Socios" to (socios?.toString() ?: "—"),
            "Rutinas" to (dash?.rutinasCreadas?.toString() ?: "—"),
            "Pendientes" to (dash?.evaluacionesPendientes?.toString() ?: "—")
        ))
        // Socios, rutinas y perfil están en la barra de abajo; aquí solo lo que no está ahí.
        AccionRapida("Vender", Icons.Rounded.ShoppingCart, Modifier.fillMaxWidth(), onClick = { onIrA(2) })
        TarjetaHorarioHoy(onHorario, recarga, esperando)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Rutinas recientes", color = PaletaMovil.Texto, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (recientes.isNotEmpty()) Text("${recientes.size}", color = ENT_GRIS, fontSize = 12.sp)
        }
        if (recientes.isEmpty()) {
            if (dash == null) EstadoVacio("Rutinas", sinDato)
            else EstadoVacio("Aún no hay rutinas", "Crea un plan para acompañar a tus socios; lo verán en su app con cada ejercicio.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                recientes.take(5).forEach { rutina -> FilaRutina(rutina) { onAbrirRutina(rutina) } }
            }
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  TAB CLIENTES
// ═══════════════════════════════════════════════════════════════════════════
@Composable
private fun TabClientes(confirmados: List<EntrenadorClienteResponse>?, sinDato: String, ap: EntAp, onCrearRutina: (String, ObjetivoFisicoResponse) -> Unit) {
    val clientes = confirmados.orEmpty()
    var elegido by remember { mutableStateOf<EntrenadorClienteResponse?>(null) }
    var consulta by rememberSaveable { mutableStateOf("") }
    val terminos = terminosBusqueda(consulta)
    val visibles = if (terminos.isEmpty()) clientes else clientes.filter { c ->
        val texto = normalizarBusqueda(listOfNotNull(c.nombres, c.apellidos, c.email, c.telefono).joinToString(" "))
        terminos.all { texto.contains(it) }
    }
    Column(
        Modifier.fillMaxSize().desplazable().padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SeccionHeader("Mis socios", if (confirmados == null) sinDato else if (clientes.size == 1) "1 socio en tu sucursal" else "${clientes.size} socios en tu sucursal")
        Spacer(Modifier.height(8.dp))
        if (confirmados == null) {
            EstadoVacio("Socios", sinDato)
        } else if (clientes.isEmpty()) {
            EstadoVacio("Sin socios en tu sucursal", "Cuando recepción registre socios en tu sucursal aparecerán aquí.")
        } else {
            if (clientes.size > 5) {
                CampoBusqueda(consulta, { consulta = it }, "Busca por nombre, correo o teléfono", MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(4.dp))
            }
            if (visibles.isEmpty()) Text("Nadie coincide con «$consulta».", color = ENT_GRIS, fontSize = 13.sp)
            visibles.forEach { c ->
                val nombre = listOfNotNull(c.nombres, c.apellidos).joinToString(" ").ifBlank { "Socio" }
                FilaTarjeta(
                    titulo = nombre,
                    detalle = c.email ?: c.telefono ?: "Sin datos de contacto",
                    onClick = { elegido = c },
                    inicio = {
                        FotoPerfilCredencial(fotoUrl = c.fotoUrl, modifier = Modifier.fillMaxSize().clip(CircleShape)) {
                            Text(iniciales(nombre), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Black, fontSize = 14.sp)
                        }
                    },
                    fin = { EstadoBadge(if (c.estadoAcceso.equals("Activo", ignoreCase = true)) "Activo" else (c.estadoAcceso ?: "Inactivo")) }
                )
            }
        }
    }
    elegido?.let { socio ->
        DetalleSocioEntrenador(socio, ap, onCerrar = { elegido = null }, onCrearRutina = { id, objetivo ->
            elegido = null
            onCrearRutina(id, objetivo)
        })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DetalleSocioEntrenador(
    socio: EntrenadorClienteResponse,
    ap: EntAp,
    onCerrar: () -> Unit,
    onCrearRutina: (String, ObjetivoFisicoResponse) -> Unit
) {
    var objetivoFisico by remember(socio.id) { mutableStateOf<ObjetivoSocioEntrenadorResponse?>(null) }
    var rutinas by remember(socio.id) { mutableStateOf<List<RutinaResumenResponse>>(emptyList()) }
    var asistencias by remember(socio.id) { mutableStateOf<List<AsistenciaHistorialResponse>>(emptyList()) }
    var error by remember(socio.id) { mutableStateOf<String?>(null) }
    var cargando by remember(socio.id) { mutableStateOf(true) }
    var intento by remember(socio.id) { mutableIntStateOf(0) }
    LaunchedEffect(socio.id, intento) {
        cargando = true; error = null
        try {
            val id = socio.id
            if (id == null) {
                error = "Este socio no tiene identificador en el sistema."
            } else {
                val r = RetrofitClient.apiService.obtenerRutinasSocio(id)
                val a = RetrofitClient.apiService.obtenerAsistenciasSocio(id)
                // El objetivo es opcional: si falla, la ficha sigue mostrando rutinas y asistencia.
                objetivoFisico = runCatching { RetrofitClient.apiService.objetivoFisicoDeSocio(id).body() }.getOrNull()
                val cuerpoRutinas = r.body()
                val cuerpoAsistencias = a.body()
                when {
                    !r.isSuccessful || cuerpoRutinas == null -> error = "No se pudieron cargar sus rutinas. ${motivoFallo(r.code())}"
                    !a.isSuccessful || cuerpoAsistencias == null -> error = "No se pudo cargar su asistencia. ${motivoFallo(a.code())}"
                    else -> { rutinas = cuerpoRutinas; asistencias = cuerpoAsistencias }
                }
            }
        } catch (e: Exception) { error = motivoFallo(null) }
        finally { cargando = false }
    }
    val nombre = listOfNotNull(socio.nombres, socio.apellidos).joinToString(" ").ifBlank { "Socio" }
    val activo = socio.estadoAcceso.equals("Activo", ignoreCase = true)
    ModalBottomSheet(onDismissRequest = onCerrar, containerColor = ENT_CARD) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(56.dp).background(ap.soft, CircleShape), contentAlignment = Alignment.Center) {
                    FotoPerfilCredencial(fotoUrl = socio.fotoUrl, modifier = Modifier.size(56.dp).clip(CircleShape)) {
                        Text(iniciales(nombre), color = ap.accent, fontWeight = FontWeight.Black, fontSize = 18.sp)
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(nombre, color = PaletaMovil.Texto, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(socio.email, socio.telefono).joinToString(" · ").ifBlank { "Sin datos de contacto" },
                        color = ENT_GRIS, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(shape = RoundedCornerShape(50), color = (if (activo) Color(0xFF22C55E) else ENT_GRIS).copy(alpha = .15f)) {
                    Text(if (activo) "Activo" else (socio.estadoAcceso ?: "Inactivo"), color = if (activo) Color(0xFF22C55E) else ENT_GRIS,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
            when {
                cargando -> Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ap.accent, strokeWidth = 2.dp)
                }
                error != null -> Column {
                    Text(error!!, color = PaletaMovil.Error, fontSize = 13.sp)
                    TextButton(onClick = { intento++ }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reintentar", color = ap.accent) }
                }
                else -> {
                    ObjetivoFisicoEntrenador(objetivoFisico, ap) { objetivo -> socio.id?.let { onCrearRutina(it, objetivo) } }
                    Spacer(Modifier.height(18.dp))
                    EntL("RUTINAS")
                    Spacer(Modifier.height(6.dp))
                    if (rutinas.isEmpty()) Text("Aún no tiene rutinas asignadas.", color = ENT_GRIS, fontSize = 13.sp)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { rutinas.forEach { FilaRutina(it) } }
                    Spacer(Modifier.height(18.dp))
                    EntL("ASISTENCIA RECIENTE")
                    Spacer(Modifier.height(6.dp))
                    if (asistencias.isEmpty()) Text("Sin entradas registradas.", color = ENT_GRIS, fontSize = 13.sp)
                    asistencias.take(10).forEach { a ->
                        val permitido = a.estado.equals("Permitido", ignoreCase = true)
                        Row(Modifier.fillMaxWidth().padding(vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).background(if (permitido) Color(0xFF22C55E) else Color(0xFFF5A524), CircleShape))
                            Spacer(Modifier.width(10.dp))
                            Text(fechaHoraLegible(a.fechaHora) ?: "Fecha desconocida", color = PaletaMovil.Texto, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Text(a.estado ?: "—", color = ENT_GRIS, fontSize = 12.sp)
                        }
                        Box(Modifier.fillMaxWidth().height(1.dp).background(ENT_BORDE))
                    }
                }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

/** Texto que se copia al campo "objetivo" de la rutina: lo que el entrenador necesita a la vista. */
/** Tipo de rutina que corresponde al objetivo del socio (el entrenador puede cambiarlo). */
internal fun tipoParaObjetivo(textoObjetivo: String?): String = when {
    textoObjetivo == null -> "Hipertrofia"
    textoObjetivo.startsWith(nombreObjetivo("BAJAR_PESO")) -> "Definición"
    textoObjetivo.startsWith(nombreObjetivo("CUERPO_ATLETICO")) -> "Resistencia"
    else -> "Hipertrofia"
}

internal fun textoObjetivoRutina(o: ObjetivoFisicoResponse): String = listOfNotNull(
    nombreObjetivo(o.objetivo),
    o.grasaCorporalPct?.let { "grasa ${numeroCorto(it)} %" },
    metaVisible(o)?.let { "${kcalAprox(it.kcal)}/día" }
).joinToString(" · ")

/**
 * Objetivo físico del socio: los datos y lo que la IA vio en la foto (la foto nunca llega
 * aquí). Desde aquí el entrenador crea la rutina con base en ese objetivo.
 */
@Composable
private fun ObjetivoFisicoEntrenador(datos: ObjetivoSocioEntrenadorResponse?, ap: EntAp, onCrearRutina: (ObjetivoFisicoResponse) -> Unit) {
    EntL("OBJETIVO FÍSICO")
    Spacer(Modifier.height(6.dp))
    val o = datos?.objetivo
    if (o == null) {
        Text("Todavía no registra su objetivo en la app.", color = ENT_GRIS, fontSize = 13.sp)
        return
    }
    val asignada = datos.rutinaAsignada == true
    Surface(shape = RoundedCornerShape(14.dp), color = ENT_BG, border = BorderStroke(1.dp, if (asignada) ENT_BORDE else ap.accent.copy(alpha = .5f))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(nombreObjetivo(o.objetivo), color = PaletaMovil.Texto, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    Text("Registrado ${fechaHoraLegible(o.fecha) ?: ""}", color = ENT_GRIS, fontSize = 11.sp)
                }
                Surface(shape = RoundedCornerShape(50), color = (if (asignada) Color(0xFF22C55E) else Color(0xFFF5A524)).copy(alpha = .15f)) {
                    Text(if (asignada) "Rutina asignada" else "Pendiente de rutina", color = if (asignada) Color(0xFF22C55E) else Color(0xFFF5A524),
                        fontSize = 11.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DatoObjetivo("Peso", "${numeroCorto(o.pesoKg)} kg")
                DatoObjetivo("Altura", "${numeroCorto(o.alturaCm)} cm")
                DatoObjetivo("IMC", numeroCorto(o.imc))
                DatoObjetivo("Grasa", "${numeroCorto(o.grasaCorporalPct)} %")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                DatoObjetivo("Brazo", o.brazoCm?.let { "${numeroCorto(it)} cm" } ?: "—")
                DatoObjetivo("Cintura", o.cinturaCm?.let { "${numeroCorto(it)} cm" } ?: "—")
                DatoObjetivo("Masa magra", "${numeroCorto(o.masaMagraKg)} kg")
                DatoObjetivo("Meta", metaVisible(o)?.let { kcalAprox(it.kcal).conMayuscula() } ?: "—")
            }
            Text("${o.sexo?.let { if (it == "FEMENINO") "Mujer" else "Hombre" } ?: ""}, ${o.edad ?: "—"} años · " +
                "${ACTIVIDADES.firstOrNull { it.first == o.actividad }?.second ?: ""} · ${o.categoriaImc ?: ""} · grasa ${textoMetodoGrasa(o.metodoGrasa).replace("tu ", "su ")}",
                color = ENT_GRIS, fontSize = 12.sp)
            o.analisisFoto?.let { a ->
                a.observaciones?.takeIf { it.isNotBlank() }?.let { Text(it, color = PaletaMovil.Texto, fontSize = 13.sp) }
                a.zonasPrioritarias.orEmpty().takeIf { it.isNotEmpty() }?.let {
                    Text("Priorizar: " + it.joinToString(", "), color = ap.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
            Button(
                onClick = { onCrearRutina(o) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = ap.accent),
                shape = RoundedCornerShape(12.dp)
            ) { Text(if (asignada) "Crear otra rutina para este objetivo" else "Crear rutina para este objetivo", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun DatoObjetivo(nombre: String, valor: String) {
    Column {
        Text(valor, color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(nombre, color = ENT_GRIS, fontSize = 11.sp)
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  TAB RUTINAS
// ═══════════════════════════════════════════════════════════════════════════
@Composable
private fun TabRutinas(confirmadas: List<RutinaResumenResponse>?, sinDato: String, onCrear: () -> Unit, onAbrir: (RutinaResumenResponse) -> Unit) {
    val rutinas = confirmadas.orEmpty()
    var limiteVisible by remember(confirmadas) { mutableIntStateOf(30) }
    Column(
        Modifier.fillMaxSize().desplazable().padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        SeccionHeader("Rutinas", when (rutinas.size) { 0 -> "Los planes que asignes a tus socios"; 1 -> "1 rutina asignada"; else -> "${rutinas.size} rutinas asignadas" })
        Spacer(Modifier.height(8.dp))
        val press = remember { MutableInteractionSource() }
        Button(
            onClick = onCrear, interactionSource = press,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).escalaAlPresionar(press),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("Crear rutina", fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(8.dp))
        if (confirmadas == null) {
            EstadoVacio("Rutinas", sinDato)
        } else if (rutinas.isEmpty()) {
            EstadoVacio("Sin rutinas creadas", "Arma la primera: elige al socio, los ejercicios de la biblioteca y las series.")
        } else {
            rutinas.take(limiteVisible).forEach { r -> FilaRutina(r) { onAbrir(r) } }
            if (limiteVisible < rutinas.size) {
                TextButton(onClick = { limiteVisible += 30 }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Ver más rutinas", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** Resumen del ejercicio en una línea: series y reps, o los datos de cardio. */
private fun EjercicioRutinaResponse.resumenEntrenador(): String {
    val partes = if (tipoEjercicio.equals("Cardio", ignoreCase = true)) listOfNotNull(
        duracionSegundos?.let { if (it >= 60) "${it / 60} min" else "$it s" },
        distanciaMetros?.let { "${it.toInt()} m" },
        velocidadNivel?.let { "vel. $it" },
        inclinacion?.let { "incl. $it%" }
    ) else listOfNotNull(
        series?.let { "$it series" },
        repeticiones?.let { "$it reps" },
        pesoSugeridoKg?.let { "${if (it % 1.0 == 0.0) it.toInt() else it} kg" },
        tiempoDescansoSegundos?.let { "${it}s descanso" }
    )
    return partes.joinToString(" · ").ifBlank { tipoEjercicio ?: "Sin datos" }
}

@Composable
private fun DetalleRutinaEntrenador(r: RutinaResumenResponse, ap: EntAp, onVolver: () -> Unit, onEditar: () -> Unit) {
    val ejercicios = r.ejercicios.orEmpty().sortedBy { it.orden ?: Int.MAX_VALUE }
    // Mismo patrón que los detalles del socio: «← Volver», encabezado, portada y tarjetas,
    // dentro de la pantalla y con la barra inferior visible.
    Column(
        Modifier.fillMaxSize().desplazable().padding(horizontal = 20.dp, vertical = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column {
            BotonVolver(onVolver)
            Spacer(Modifier.height(8.dp))
            SeccionHeader(
                r.nombre ?: r.objetivo ?: "Rutina sin nombre",
                listOfNotNull(tipoLegible(r.tipoRutina), r.generoObjetivo, if (r.esGlobal == true) "Global" else null).joinToString(" · ")
                    .ifBlank { "Detalle de la rutina" }
            )
        }
        r.imagenUrl?.takeIf { it.isNotBlank() }?.let {
            PortadaMovil(it, Modifier.fillMaxWidth().height(190.dp)) {}
        }
        Surface(shape = RoundedCornerShape(16.dp), color = PaletaMovil.Tarjeta, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                val filas = listOf(
                    "Socio" to (r.socio?.takeIf { it.isNotBlank() } ?: if (r.esGlobal == true) "Todos los socios" else "Sin socio"),
                    "Vigencia" to "${fechaMovil(r.fechaInicio)} – ${fechaMovil(r.fechaFin)}",
                    "Objetivo" to (r.objetivo?.takeIf { it.isNotBlank() } ?: "Sin objetivo"),
                    "Notas" to (r.notas?.takeIf { it.isNotBlank() } ?: "Sin notas")
                )
                filas.forEachIndexed { i, (titulo, valor) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                        Text(titulo, color = PaletaMovil.TextoSecundario, fontSize = 13.sp, modifier = Modifier.weight(0.32f))
                        Text(valor, color = PaletaMovil.Texto, fontSize = 13.sp, textAlign = TextAlign.End, modifier = Modifier.weight(0.68f))
                    }
                    if (i < filas.lastIndex) HorizontalDivider(color = PaletaMovil.Texto.copy(alpha = 0.07f))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Ejercicios", color = PaletaMovil.Texto, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${ejercicios.size}", color = ENT_GRIS, fontSize = 12.sp)
        }
        if (ejercicios.isEmpty()) {
            EstadoVacio("Sin ejercicios", "Edita la rutina para agregar ejercicios de la biblioteca.")
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ejercicios.forEachIndexed { i, ej ->
                    FilaTarjeta(
                        titulo = ej.ejercicio ?: "Ejercicio",
                        detalle = listOfNotNull(ej.resumenEntrenador(), ej.notas?.takeIf { it.isNotBlank() }).joinToString(" · "),
                        inicio = { Text("${i + 1}", color = MaterialTheme.colorScheme.primary, fontSize = 14.sp, fontWeight = FontWeight.Black) },
                        fin = ej.grupoMuscular?.takeIf { it.isNotBlank() }?.let { grupo ->
                            {
                                Surface(shape = RoundedCornerShape(8.dp), color = tinteAcento()) {
                                    Text(grupo, color = MaterialTheme.colorScheme.primary, fontSize = 9.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp), maxLines = 1)
                                }
                            }
                        }
                    )
                }
            }
        }
        val press = remember { MutableInteractionSource() }
        Button(
            onClick = onEditar, interactionSource = press,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).escalaAlPresionar(press),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("Editar rutina", fontWeight = FontWeight.SemiBold)
        }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  TAB PERFIL
// ═══════════════════════════════════════════════════════════════════════════
@Composable
private fun TabPerfil(
    perfil: EntrenadorPerfilResponse?,
    appConfig: AppConfigResponse,
    ap: EntAp,
    onCerrarSesion: () -> Unit,
    onRecargar: () -> Unit,
    dash: EntrenadorDashboardResponse? = null,
    clientesTotales: Int? = null,
    sinDato: String = "—"
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var editando by remember { mutableStateOf(false) }
    var nombres by remember(perfil?.id, perfil?.nombres) { mutableStateOf(perfil?.nombres.orEmpty()) }
    var apellidos by remember(perfil?.id, perfil?.apellidos) { mutableStateOf(perfil?.apellidos.orEmpty()) }
    var telefono by remember(perfil?.id, perfil?.telefono) { mutableStateOf(perfil?.telefono.orEmpty()) }
    var especialidad by remember(perfil?.id, perfil?.especialidad) { mutableStateOf(perfil?.especialidad.orEmpty()) }
    var errorPerfil by remember { mutableStateOf<String?>(null) }
    var errorEdicion by remember { mutableStateOf<String?>(null) }
    var guardandoPerfil by remember { mutableStateOf(false) }
    var subiendoFoto by remember { mutableStateOf(false) }
    // La foto se muestra apenas se sube, sin esperar a que termine la recarga del perfil.
    var fotoLocal by remember { mutableStateOf<String?>(null) }
    val foto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            subiendoFoto = true; errorPerfil = null
            try {
                val data = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri).use { BitmapFactory.decodeStream(it) }
                        ?.let { comprimirParaPerfil(it) }
                }
                if (data == null) {
                    errorPerfil = "No se pudo leer esa imagen. Prueba con otra foto."
                } else {
                    val r = RetrofitClient.apiService.actualizarFotoPerfil(ActualizarFotoRequest(data))
                    if (!r.isSuccessful || r.body() == null) {
                        errorPerfil = mensajeDeError(r.errorBody()?.string()) ?: "No se pudo guardar la foto. ${motivoFallo(r.code())}"
                    } else {
                        fotoLocal = data
                        onRecargar()
                    }
                }
            } catch (e: Exception) {
                errorPerfil = "No se pudo guardar la foto. ${motivoFallo(null)}"
            } finally { subiendoFoto = false }
        }
    }
    val camposEdicion = OutlinedTextFieldDefaults.colors(
        focusedTextColor = PaletaMovil.Texto, unfocusedTextColor = PaletaMovil.Texto,
        focusedBorderColor = ap.accent, unfocusedBorderColor = ENT_BORDE,
        focusedLabelColor = ap.accent, unfocusedLabelColor = ENT_GRIS, cursorColor = ap.accent
    )
    if (editando) AlertDialog(
        onDismissRequest = { if (!guardandoPerfil) editando = false },
        title = { Text("Editar perfil", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nombres, { nombres = it; errorEdicion = null }, label = { Text("Nombre") }, singleLine = true, colors = camposEdicion)
                OutlinedTextField(apellidos, { apellidos = it; errorEdicion = null }, label = { Text("Apellidos") }, singleLine = true, colors = camposEdicion)
                OutlinedTextField(telefono, { telefono = it; errorEdicion = null }, label = { Text("Teléfono") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), colors = camposEdicion)
                OutlinedTextField(especialidad, { especialidad = it; errorEdicion = null }, label = { Text("Especialidad") }, singleLine = true, colors = camposEdicion)
                errorEdicion?.let { Text(it, color = PaletaMovil.Error, fontSize = 13.sp) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    guardandoPerfil = true; errorEdicion = null
                    scope.launch {
                        try {
                            val r = RetrofitClient.apiService.actualizarPerfilEntrenador(
                                ActualizarPerfilEntrenadorRequest(nombres.trim(), apellidos.trim(), telefono.trim(), especialidad.trim()))
                            if (!r.isSuccessful || r.body() == null) {
                                errorEdicion = mensajeDeError(r.errorBody()?.string()) ?: "No se pudo guardar. ${motivoFallo(r.code())}"
                            } else {
                                editando = false; onRecargar()
                            }
                        } catch (e: Exception) { errorEdicion = "No se pudo guardar. ${motivoFallo(null)}" }
                        finally { guardandoPerfil = false }
                    }
                },
                enabled = nombres.isNotBlank() && !guardandoPerfil,
                colors = ButtonDefaults.buttonColors(containerColor = ap.accent),
                shape = RoundedCornerShape(12.dp)
            ) {
                if (guardandoPerfil) CircularProgressIndicator(Modifier.size(16.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp)
                else Text("Guardar", color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = { editando = false }, enabled = !guardandoPerfil) { Text("Cancelar", color = ENT_GRIS) } },
        containerColor = ENT_CARD,
        shape = RoundedCornerShape(16.dp)
    )
    val nombre   = listOfNotNull(perfil?.nombres, perfil?.apellidos).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "Entrenador" }
    // «Sin…» y «0» solo si la API lo confirmó.
    val correo   = perfil?.let { it.email?.ifBlank { null } ?: "Sin correo registrado" } ?: sinDato
    val sucursal = perfil?.let { it.sucursal?.ifBlank { null } ?: sucursalPrincipalTexto(appConfig) } ?: sinDato
    // Lista equivalente a la del socio: así el perfil queda equilibrado, sin huecos grandes.
    val detalles = listOf(
        "Teléfono" to (perfil?.let { it.telefono?.takeIf(String::isNotBlank) ?: "Sin registrar" } ?: sinDato),
        "Rol" to rolLegible(perfil?.rol ?: "ENTRENADOR"), // se sabe por la sesión
        "Rutinas creadas" to ((dash?.rutinasCreadas ?: perfil?.rutinasCreadas)?.toString() ?: if (dash == null) sinDato else "0"),
        "Evaluaciones por hacer" to (dash?.let { (it.evaluacionesPendientes ?: 0).toString() } ?: sinDato),
        "Estado de la cuenta" to (perfil?.let { if (it.activo == false) "Inactiva" else "Activa" } ?: sinDato)
    )
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
      val altoVisible = maxHeight - LocalAltoBarra.current
      Column(Modifier.fillMaxSize().desplazable()) {
        CredencialSistemaCard(
            altoMinimo = altoVisible,
            bloque2 = "Socios a cargo" to ((dash?.clientesAsignados ?: clientesTotales)?.toString() ?: sinDato),
            nombre = nombre, correo = correo,
            bloqueTitulo = "Especialidad",
            bloqueValor  = perfil?.let { it.especialidad?.ifBlank { null } ?: "Sin especialidad" } ?: sinDato,
            sucursal = sucursal, permisos = rolLegible(perfil?.rol ?: "ENTRENADOR"),
            detalles = detalles, appConfig = appConfig,
            fotoUrl = fotoLocal ?: perfil?.fotoUrl,
            subiendoFoto = subiendoFoto,
            onCambiarFoto = { foto.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            acciones = {
                errorPerfil?.let { Text(it, color = PaletaMovil.Error, fontSize = 13.sp) }
                AccionesPerfil("Editar perfil", {
                    // El formulario en blanco borraría los datos que no llegaron.
                    if (perfil != null) { errorEdicion = null; editando = true }
                    else errorPerfil = "No se cargaron tus datos todavía."
                }, onCerrarSesion)
            }
        )
      }
    }
}

// ═══════════════════════════════════════════════════════════════════════════
//  CREAR RUTINA — pantalla completa (sin Scaffold anidado)
// ═══════════════════════════════════════════════════════════════════════════
private val TIPOS_RUTINA    = listOf("Hipertrofia", "Fuerza", "Definición", "Resistencia", "Salud")
private val TIPOS_EJERCICIO = listOf("Fuerza", "Cardio", "Movilidad", "Funcional", "Estiramiento")
private val GENEROS         = listOf("Hombres", "Mujeres", "Todos")

/**
 * Ejercicio en edición. Series y repeticiones se guardan como texto para poder borrar el campo y
 * escribir otro número (antes un campo vacío volvía solo al valor anterior). Los datos que la
 * app no edita (días, cardio) se conservan tal como vinieron de la API.
 */
private data class EjEd(
    val id: Long = 0L, val nombre: String = "",
    val tipo: String = "Fuerza", val series: String = "3", val reps: String = "12",
    val peso: String = "", val descanso: String = "60", val nota: String = "", val orden: Int = 1,
    val diaProgramado: String? = null, val diaSemana: Int? = null,
    val velocidadNivel: Double? = null, val inclinacion: Double? = null,
    val duracionSegundos: Int? = null, val distanciaMetros: Double? = null
) {
    val seriesNum get() = series.toIntOrNull() ?: 0
    val repsNum get() = reps.toIntOrNull() ?: 0
    val completo get() = id != 0L && seriesNum in 1..50 && repsNum in 1..500
}
private fun EjEd.toReq() = RutinaDetalleRequest(
    idEjercicio = id, tipoEjercicio = tipo, series = seriesNum, repeticiones = repsNum,
    diaProgramado = diaProgramado, diaSemana = diaSemana,
    pesoSugeridoKg = peso.replace(',', '.').toDoubleOrNull(),
    velocidadNivel = velocidadNivel, inclinacion = inclinacion,
    duracionSegundos = duracionSegundos, distanciaMetros = distanciaMetros,
    tiempoDescansoSegundos = descanso.toIntOrNull(),
    notas = nota.ifBlank { null }, orden = orden
)

@Composable
private fun PantallaCrearRutina(
    rutinaInicial: RutinaResumenResponse? = null,
    perfil:     EntrenadorPerfilResponse?,
    clientes:   List<EntrenadorClienteResponse>,
    ejercicios: androidx.compose.runtime.snapshots.SnapshotStateList<EjercicioCatalogoResponse>,
    ap:         EntAp,
    socioInicial: String? = null,
    objetivoInicial: String? = null,
    generoInicial: String? = null,
    onVolver:   () -> Unit,
    onGuardado: () -> Unit
) {
    val ctx = LocalContext.current

    var esGlobal   by remember { mutableStateOf(rutinaInicial?.esGlobal == true) }
    var clienteId  by remember { mutableStateOf(rutinaInicial?.socioId ?: socioInicial.orEmpty()) }
    var nombre     by remember { mutableStateOf(rutinaInicial?.nombre ?: objetivoInicial?.substringBefore(" ·")?.let { "Plan: $it" }.orEmpty()) }
    var tipo       by remember { mutableStateOf(rutinaInicial?.tipoRutina ?: tipoParaObjetivo(objetivoInicial)) }
    var genero     by remember { mutableStateOf(rutinaInicial?.generoObjetivo ?: generoInicial ?: GENEROS[2]) }
    var objetivo   by remember { mutableStateOf(rutinaInicial?.objetivo ?: objetivoInicial.orEmpty()) }
    var notasRut   by remember { mutableStateOf(rutinaInicial?.notas.orEmpty()) }
    var fInicio    by remember { mutableStateOf(rutinaInicial?.fechaInicio ?: calToIso(calHoy())) }
    var fFin       by remember { mutableStateOf(rutinaInicial?.fechaFin ?: calMas(28)) }
    val listaEj    = remember { mutableStateListOf<EjEd>() }
    LaunchedEffect(rutinaInicial?.id) {
        listaEj.clear()
        rutinaInicial?.ejercicios.orEmpty().sortedBy { it.orden ?: Int.MAX_VALUE }.forEachIndexed { i, e ->
            listaEj.add(EjEd(id = e.ejercicioId ?: 0L, nombre = e.ejercicio.orEmpty(),
                tipo = e.tipoEjercicio ?: "Fuerza", series = (e.series ?: 3).toString(), reps = (e.repeticiones ?: 12).toString(),
                peso = e.pesoSugeridoKg?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }.orEmpty(),
                descanso = e.tiempoDescansoSegundos?.toString() ?: "60", nota = e.notas.orEmpty(), orden = i + 1,
                diaProgramado = e.diaProgramado, diaSemana = e.diaSemana,
                velocidadNivel = e.velocidadNivel, inclinacion = e.inclinacion,
                duracionSegundos = e.duracionSegundos, distanciaMetros = e.distanciaMetros))
        }
    }

    var openTipo   by remember { mutableStateOf(false) }
    var openGenero by remember { mutableStateOf(false) }
    var guardando  by remember { mutableStateOf(false) }
    var buscarParaIndice by remember { mutableStateOf<Int?>(null) }
    var errMsg     by remember { mutableStateOf<String?>(null) }
    var errorBiblioteca by remember { mutableStateOf(false) }
    var confirmarDescartar by remember { mutableStateOf(false) }
    val scope      = rememberCoroutineScope()
    val scrollFormulario = rememberScrollState()
    // El aviso de error vive arriba del formulario y el botón de guardar abajo: al fallar se
    // sube para que se vea (antes parecía que el botón no hacía nada).
    LaunchedEffect(errMsg) { if (errMsg != null) scrollFormulario.animateScrollTo(0) }

    // Salir con cambios sin guardar pide confirmación (atrás del teléfono o la X).
    fun intentarSalir() {
        if (guardando) return
        if (listaEj.isNotEmpty() || (rutinaInicial == null && clienteId.isNotBlank())) confirmarDescartar = true else onVolver()
    }
    BackHandler { intentarSalir() }
    if (confirmarDescartar) {
        AlertDialog(
            onDismissRequest = { confirmarDescartar = false },
            title = { Text("¿Descartar cambios?", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold) },
            text = { Text("Lo que llevas de esta rutina no se ha guardado.", color = ENT_GRIS) },
            confirmButton = { TextButton(onClick = { confirmarDescartar = false; onVolver() }) { Text("Descartar", color = ap.accent, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = { confirmarDescartar = false }) { Text("Seguir editando", color = PaletaMovil.Texto) } },
            containerColor = ENT_CARD,
            shape = RoundedCornerShape(16.dp)
        )
    }

    // Auto-completar nombre y objetivo al cambiar tipo/género
    LaunchedEffect(tipo, genero) {
        if (rutinaInicial == null && (nombre.isBlank() || nombre.startsWith("Rutina")))
            nombre = when (genero) { "Hombres" -> "Rutina hombre - $tipo"; "Mujeres" -> "Rutina mujer - $tipo"; else -> "Rutina mixta - $tipo" }
    }
    LaunchedEffect(genero) {
        if (rutinaInicial == null && objetivo.isBlank()) objetivo = when (genero) {
            "Hombres" -> "Hipertrofia, fuerza progresiva y control técnico."
            "Mujeres" -> "Tonificación, glúteos, fuerza funcional y resistencia."
            else      -> "Plan equilibrado adaptable para cualquier socio."
        }
    }

    fun abrirFecha(iso: String, onOk: (String) -> Unit) {
        val cal = isoACal(iso)
        DatePickerDialog(ctx, { _, y, m, d -> onOk("%04d-%02d-%02d".format(y, m + 1, d)) },
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    // Lo que falta para poder guardar, en palabras: antes el botón quedaba gris sin explicar por qué.
    val faltantes = buildList {
        if (perfil?.id.isNullOrBlank()) add("tu perfil de entrenador no cargó (vuelve y reintenta)")
        if (!esGlobal && clienteId.isBlank()) add("elegir el socio")
        if (nombre.isBlank()) add("el nombre")
        if (objetivo.isBlank()) add("el objetivo")
        if (fFin <= fInicio) add("una fecha de fin posterior al inicio")
        if (listaEj.isEmpty()) add("al menos un ejercicio")
        else if (listaEj.any { it.id == 0L }) add("elegir cada ejercicio de la biblioteca")
        else if (listaEj.any { !it.completo }) add("series y repeticiones mayores que cero")
    }
    val valido = faltantes.isEmpty()

    fun guardar() {
        if (!valido || guardando) return
        guardando = true; errMsg = null
        scope.launch {
            try {
                val request = RutinaRequest(
                    idSocio = if (esGlobal) null else clienteId.ifBlank { null },
                    idEntrenador = perfil?.id.orEmpty(),
                    esGlobal = esGlobal, nombre = nombre.trim(),
                    imagenUrl = rutinaInicial?.imagenUrl?.takeIf { it.isNotBlank() },
                    tipoRutina = tipo, generoObjetivo = genero,
                    fechaInicio = fInicio, fechaFin = fFin,
                    objetivo = objetivo.trim(), notas = notasRut.ifBlank { null },
                    detalles = listaEj.map { it.toReq() }
                )
                val correcto = if (rutinaInicial?.id != null) {
                    val respuesta = RetrofitClient.apiService.actualizarRutina(rutinaInicial.id.orEmpty(), request)
                    if (!respuesta.isSuccessful || respuesta.body() == null) {
                        errMsg = mensajeDeError(respuesta.errorBody()?.string()) ?: "No se pudo actualizar la rutina. ${motivoFallo(respuesta.code())}"
                        false
                    } else true
                } else {
                    val respuesta = RetrofitClient.apiService.crearRutina(request)
                    if (!respuesta.isSuccessful || respuesta.body() == null) {
                        errMsg = mensajeDeError(respuesta.errorBody()?.string()) ?: "No se pudo crear la rutina. ${motivoFallo(respuesta.code())}"
                        false
                    } else true
                }
                if (correcto) {
                    android.widget.Toast.makeText(ctx, if (rutinaInicial?.id != null) "Rutina actualizada" else "Rutina asignada", android.widget.Toast.LENGTH_SHORT).show()
                    onGuardado()
                } else {
                    guardando = false
                }
            } catch (e: Exception) { errMsg = "No se pudo guardar la rutina. ${motivoFallo(null)}"; guardando = false }
        }
    }

    // Pantalla completa con insets correctos
    Column(
        Modifier.fillMaxSize().background(ENT_BG).statusBarsPadding().navigationBarsPadding().imePadding()
    ) {
        // ── Contenido scrollable ──────────────────────────────────────────
        // Mismo encabezado que el resto de la app: «← Volver» y título de sección.
        Column(Modifier.weight(1f).verticalScroll(scrollFormulario).padding(horizontal = 20.dp, vertical = 14.dp)) {
            BotonVolver(::intentarSalir)
            Spacer(Modifier.height(8.dp))
            SeccionHeader(
                if (rutinaInicial != null) "Editar rutina" else "Nueva rutina",
                if (esGlobal) "Global · para todos los socios" else "Plan personal para un socio"
            )
            Spacer(Modifier.height(18.dp))

            // Banner error
            if (errMsg != null) {
                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), color = ap.soft, border = BorderStroke(1.dp, ap.accent.copy(.3f))) {
                    Column(Modifier.padding(12.dp)) {
                        Text(errMsg!!, color = ap.accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = {
                            if (!errorBiblioteca) { guardar(); return@TextButton }
                            scope.launch {
                                try {
                                    val r = RetrofitClient.apiService.listarEjercicios()
                                    val cuerpo = r.body().takeIf { r.isSuccessful }
                                        ?: throw IllegalStateException("No se pudo cargar la biblioteca (${r.code()})")
                                    ejercicios.clear(); ejercicios.addAll(cuerpo); errMsg = null; errorBiblioteca = false
                                } catch (e: Exception) { errMsg = motivoFallo(null) }
                            }
                        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reintentar") }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            // ALCANCE
            EntL("ALCANCE")
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                EntSeg("Personal", Icons.Rounded.Person, !esGlobal, ap, Modifier.weight(1f)) { esGlobal = false }
                EntSeg("Global",   Icons.Rounded.People, esGlobal,  ap, Modifier.weight(1f)) { esGlobal = true }
            }

            Spacer(Modifier.height(16.dp))

            // SOCIO
            if (!esGlobal) {
                EntL("SOCIO DEL GYM")
                Spacer(Modifier.height(6.dp))
                if (clientes.isEmpty()) {
                    Text("Aún no tienes socios asignados.", color = ENT_GRIS, fontSize = 13.sp)
                } else {
                    // La lista aparece solo al escribir: con muchos socios el menú ocupaba la pantalla.
                    BuscadorPersona(
                        personas = clientes.mapNotNull { c ->
                            c.id?.let { PersonaBuscable(it, listOfNotNull(c.nombres, c.apellidos).joinToString(" "), c.email ?: c.telefono) }
                        },
                        seleccionadoId = clienteId.ifBlank { null },
                        acento = ap.accent,
                        onElegir = { clienteId = it?.id ?: "" }
                    )
                }
                Spacer(Modifier.height(14.dp))
            }

            // NOMBRE
            EntL("NOMBRE DE RUTINA")
            Spacer(Modifier.height(6.dp))
            EntTF(nombre, "Ej. Rutina mujer - Glúteos", ap) { nombre = it }

            Spacer(Modifier.height(14.dp))

            // TIPO + GÉNERO
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    EntL("TIPO")
                    Spacer(Modifier.height(6.dp))
                    Box {
                        EntDrop(tipoLegible(tipo).orEmpty(), null, ap, false) { openTipo = true }
                        DropdownMenu(openTipo, { openTipo = false }, Modifier.background(PaletaMovil.Tarjeta)) {
                            TIPOS_RUTINA.forEach { t ->
                                DropdownMenuItem(text = { Text(t, color = if (t == tipoLegible(tipo)) ap.accent else PaletaMovil.Texto, fontWeight = if (t == tipoLegible(tipo)) FontWeight.Black else FontWeight.Normal) }, onClick = { tipo = t; openTipo = false })
                            }
                        }
                    }
                }
                Column(Modifier.weight(1f)) {
                    EntL("GÉNERO")
                    Spacer(Modifier.height(6.dp))
                    Box {
                        EntDrop(genero, null, ap, false) { openGenero = true }
                        DropdownMenu(openGenero, { openGenero = false }, Modifier.background(PaletaMovil.Tarjeta)) {
                            GENEROS.forEach { g ->
                                DropdownMenuItem(text = { Text(g, color = if (g == genero) ap.accent else PaletaMovil.Texto, fontWeight = if (g == genero) FontWeight.Black else FontWeight.Normal) }, onClick = { genero = g; openGenero = false })
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // FECHAS
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    EntL("FECHA INICIO")
                    Spacer(Modifier.height(6.dp))
                    EntFecha(isoADisplay(fInicio), ap) { abrirFecha(fInicio) { fInicio = it } }
                }
                Column(Modifier.weight(1f)) {
                    EntL("FECHA FIN")
                    Spacer(Modifier.height(6.dp))
                    EntFecha(isoADisplay(fFin), ap) { abrirFecha(fFin) { fFin = it } }
                }
            }

            Spacer(Modifier.height(14.dp))

            // OBJETIVO
            EntL("OBJETIVO")
            Spacer(Modifier.height(6.dp))
            EntTF(objetivo, "Ej. Hipertrofia, fuerza progresiva…", ap) { objetivo = it }

            Spacer(Modifier.height(14.dp))

            // NOTAS
            EntL("NOTAS (opcional)")
            Spacer(Modifier.height(6.dp))
            EntTA(notasRut, "Indicaciones generales, calentamiento…", ap) { notasRut = it }

            Spacer(Modifier.height(22.dp))

            // EJERCICIOS
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(3.dp).height(15.dp).background(ap.accent, RoundedCornerShape(2.dp)))
                        Spacer(Modifier.width(8.dp))
                        Text("Ejercicios del plan", color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.Black)
                    }
                    Text(if (listaEj.size == 1) "1 añadido" else "${listaEj.size} añadidos", color = ENT_GRIS, fontSize = 11.sp, modifier = Modifier.padding(start = 11.dp))
                }
                OutlinedButton(
                    onClick = {
                        listaEj.add(EjEd(id = 0L, nombre = "", orden = listaEj.size + 1))
                        buscarParaIndice = listaEj.lastIndex
                    },
                    enabled = true,
                    border  = BorderStroke(1.dp, ap.accent.copy(.5f)),
                    shape   = RoundedCornerShape(12.dp),
                    colors  = ButtonDefaults.outlinedButtonColors(contentColor = ap.accent)
                ) {
                    Icon(Icons.Rounded.Add, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Agregar", fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (ejercicios.isEmpty()) {
                Spacer(Modifier.height(10.dp))
                Surface(Modifier.fillMaxWidth(), RoundedCornerShape(12.dp), color = ENT_CARD, border = BorderStroke(1.dp, ENT_BORDE)) {
                    Text("La biblioteca de ejercicios está vacía o no cargó. Toca «Agregar» para reintentar o crear uno.", color = ENT_GRIS, fontSize = 12.sp, modifier = Modifier.padding(14.dp))
                }
            }

            Spacer(Modifier.height(12.dp))

            listaEj.forEachIndexed { idx, ej ->
                EjBloque(idx, ej, ap, { listaEj[idx] = it }, onElegirEjercicio = { buscarParaIndice = idx }) {
                    listaEj.removeAt(idx)
                    listaEj.forEachIndexed { i, e -> listaEj[i] = e.copy(orden = i + 1) }
                }
                Spacer(Modifier.height(10.dp))
            }

            buscarParaIndice?.let { indice ->
                SelectorEjercicioSheet(
                    ejercicios = ejercicios,
                    seleccionadoId = listaEj.getOrNull(indice)?.id,
                    acento = ap.accent,
                    onElegir = { e ->
                        listaEj.getOrNull(indice)?.let { actual -> listaEj[indice] = actual.copy(id = e.id ?: 0L, nombre = e.nombre.orEmpty()) }
                        buscarParaIndice = null
                    },
                    onCatalogoActualizado = {
                        scope.launch {
                            try {
                                val r = RetrofitClient.apiService.listarEjercicios()
                                val cuerpo = r.body()
                                if (r.isSuccessful && cuerpo != null) {
                                    ejercicios.clear(); ejercicios.addAll(cuerpo)
                                } else {
                                    errMsg = "No se pudo actualizar la biblioteca. ${motivoFallo(r.code())}"
                                    errorBiblioteca = true
                                }
                            } catch (e: Exception) {
                                errMsg = "No se pudo actualizar la biblioteca. ${motivoFallo(null)}"
                                errorBiblioteca = true
                            }
                        }
                    },
                    onCerrar = { buscarParaIndice = null }
                )
            }

            Spacer(Modifier.height(18.dp))

            if (faltantes.isNotEmpty() && !guardando) {
                Text(
                    "Para guardar falta: " + faltantes.joinToString(", ") + ".",
                    color = ENT_GRIS, fontSize = 12.sp, lineHeight = 17.sp
                )
                Spacer(Modifier.height(10.dp))
            }

            // Botón guardar
            Button(
                onClick  = ::guardar,
                enabled  = valido && !guardando,
                modifier = Modifier.fillMaxWidth().height(52.dp),
                colors   = ButtonDefaults.buttonColors(containerColor = ap.accent, disabledContainerColor = ap.soft),
                shape    = RoundedCornerShape(16.dp)
            ) {
                if (guardando) { CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.onPrimary, strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
                else { Icon(Icons.Rounded.FitnessCenter, null, modifier = Modifier.size(17.dp)); Spacer(Modifier.width(7.dp)) }
                Text(if (guardando) "Guardando…" else if (rutinaInicial != null) "Guardar cambios" else if (esGlobal) "Asignar a todos" else "Asignar rutina",
                    color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Black, fontSize = 14.sp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

// ─── Bloque ejercicio — estado aislado ──────────────────────────────────────
@Composable
private fun EjBloque(idx: Int, ej: EjEd, ap: EntAp, onChange: (EjEd) -> Unit, onElegirEjercicio: () -> Unit, onDel: () -> Unit) {
    var openTipo by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxWidth(), RoundedCornerShape(16.dp), color = ENT_CARD, border = BorderStroke(1.dp, ENT_BORDE)) {
        Column(Modifier.padding(14.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).background(ap.soft, CircleShape), contentAlignment = Alignment.Center) {
                        Text("${idx + 1}", color = ap.accent, fontSize = 11.sp, fontWeight = FontWeight.Black)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text("EJERCICIO ${idx + 1}", color = ap.accent, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
                IconButton(onClick = onDel, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Rounded.Delete, "Eliminar ejercicio", tint = ENT_GRIS, modifier = Modifier.size(16.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            EntL("EJERCICIO")
            Spacer(Modifier.height(4.dp))
            EntDrop(ej.nombre.ifBlank { "Buscar en la biblioteca" }, Icons.Rounded.Search, ap, ej.id == 0L, onClick = onElegirEjercicio)
            Spacer(Modifier.height(10.dp))
            EntL("TIPO")
            Spacer(Modifier.height(4.dp))
            Box {
                EntDrop(ej.tipo, null, ap, false) { openTipo = true }
                DropdownMenu(openTipo, { openTipo = false }, Modifier.background(PaletaMovil.Tarjeta)) {
                    TIPOS_EJERCICIO.forEach { t ->
                        DropdownMenuItem(text = { Text(t, color = if (t == ej.tipo) ap.accent else PaletaMovil.Texto) }, onClick = { onChange(ej.copy(tipo = t)); openTipo = false })
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            EntL("SERIES · REPS · PESO KG · DESCANSO SEG")
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                EntNum("Series",  ej.series,   "3",  ej.series.isNotEmpty() && ej.seriesNum !in 1..50)  { v -> onChange(ej.copy(series = v.filter(Char::isDigit).take(2))) }
                EntNum("Reps",    ej.reps,     "12", ej.reps.isNotEmpty() && ej.repsNum !in 1..500)    { v -> onChange(ej.copy(reps = v.filter(Char::isDigit).take(3))) }
                EntNum("Peso kg", ej.peso,     "—",  false, decimal = true) { v -> onChange(ej.copy(peso = v.filter { it.isDigit() || it == '.' || it == ',' }.take(6))) }
                EntNum("Desc. s", ej.descanso, "60", false) { v -> onChange(ej.copy(descanso = v.filter(Char::isDigit).take(4))) }
            }
            if (ej.tipo.equals("Cardio", ignoreCase = true) && (ej.duracionSegundos != null || ej.distanciaMetros != null)) {
                Spacer(Modifier.height(6.dp))
                Text("Los datos de cardio (duración, distancia) se conservan; se editan desde la web.", color = ENT_GRIS, fontSize = 11.sp)
            }
            Spacer(Modifier.height(10.dp))
            EntL("NOTA (opcional)")
            Spacer(Modifier.height(4.dp))
            OutlinedTextField(
                value = ej.nota, onValueChange = { onChange(ej.copy(nota = it)) },
                placeholder = { Text("Ej. Controlar técnica, tempo 3-1-1…", color = ENT_GRIS, fontSize = 12.sp) },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = PaletaMovil.Texto, unfocusedTextColor = PaletaMovil.Texto,
                    focusedBorderColor = ENT_GRIS.copy(.4f), unfocusedBorderColor = ENT_BORDE,
                    focusedContainerColor = ENT_CARD2, unfocusedContainerColor = ENT_CARD2
                ),
                shape = RoundedCornerShape(12.dp), textStyle = TextStyle(fontSize = 13.sp),
                modifier = Modifier.fillMaxWidth(), singleLine = true
            )
        }
    }
}

// ─── UI helpers ──────────────────────────────────────────────────────────────
@Composable private fun EntL(text: String) =
    Text(text, color = ENT_GRIS, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)

@Composable private fun EntSeg(label: String, icon: ImageVector, activo: Boolean, ap: EntAp, modifier: Modifier, onClick: () -> Unit) {
    Surface(modifier.clickable { onClick() }, RoundedCornerShape(12.dp), color = if (activo) ap.soft else ENT_CARD2, border = BorderStroke(1.dp, if (activo) ap.accent.copy(.55f) else ENT_BORDE)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 13.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = if (activo) ap.accent else ENT_GRIS, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, color = if (activo) ap.accent else ENT_GRIS, fontSize = 13.sp, fontWeight = if (activo) FontWeight.Black else FontWeight.Medium)
        }
    }
}

@Composable private fun EntDrop(label: String, icono: ImageVector?, ap: EntAp, vacio: Boolean, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable { onClick() }, RoundedCornerShape(12.dp), color = ENT_CARD2, border = BorderStroke(1.dp, ENT_BORDE)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icono != null) { Icon(icono, null, tint = ENT_GRIS, modifier = Modifier.size(15.dp)); Spacer(Modifier.width(9.dp)) }
            Text(label, color = if (vacio) ENT_GRIS else PaletaMovil.Texto, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.Rounded.KeyboardArrowDown, null, tint = ENT_GRIS, modifier = Modifier.size(17.dp))
        }
    }
}

@Composable private fun EntFecha(label: String, ap: EntAp, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable { onClick() }, RoundedCornerShape(12.dp), color = ENT_CARD2, border = BorderStroke(1.dp, ENT_BORDE)) {
        Row(Modifier.padding(13.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CalendarMonth, null, tint = ap.accent, modifier = Modifier.size(15.dp))
            Spacer(Modifier.width(9.dp))
            Text(label, color = PaletaMovil.Texto, fontSize = 13.sp, modifier = Modifier.weight(1f))
        }
    }
}

@Composable private fun EntTF(v: String, ph: String, ap: EntAp, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = v, onValueChange = onChange,
        placeholder = { Text(ph, color = ENT_GRIS, fontSize = 13.sp) },
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = PaletaMovil.Texto, unfocusedTextColor = PaletaMovil.Texto,
            focusedBorderColor = ap.accent.copy(.7f), unfocusedBorderColor = ENT_BORDE,
            cursorColor = ap.accent, focusedContainerColor = ENT_CARD2, unfocusedContainerColor = ENT_CARD2
        ),
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth(), singleLine = true
    )
}

@Composable private fun EntTA(v: String, ph: String, ap: EntAp, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = v, onValueChange = onChange,
        placeholder = { Text(ph, color = ENT_GRIS, fontSize = 13.sp) },
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = PaletaMovil.Texto, unfocusedTextColor = PaletaMovil.Texto,
            focusedBorderColor = ap.accent.copy(.6f), unfocusedBorderColor = ENT_BORDE,
            cursorColor = ap.accent, focusedContainerColor = ENT_CARD2, unfocusedContainerColor = ENT_CARD2
        ),
        shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp), maxLines = 4
    )
}

@Composable private fun EntNum(label: String, value: String, hint: String, invalido: Boolean, decimal: Boolean = false, onChange: (String) -> Unit) {
    Surface(Modifier.width(82.dp), RoundedCornerShape(12.dp), color = ENT_CARD, border = BorderStroke(1.dp, if (invalido) PaletaMovil.Error else ENT_BORDE)) {
        Column(Modifier.padding(10.dp)) {
            Text(label, color = ENT_GRIS, fontSize = 9.sp, fontWeight = FontWeight.Black, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            BasicTextField(
                value = value, onValueChange = onChange,
                textStyle = TextStyle(color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
                singleLine = true,
                cursorBrush = androidx.compose.ui.graphics.SolidColor(Color.White),
                // El hint se pinta debajo del campo: antes reemplazaba al campo y el cursor desaparecía.
                decorationBox = { inner -> Box { if (value.isEmpty()) Text(hint, color = ENT_GRIS, fontSize = 14.sp); inner() } }
            )
        }
    }
}

