package com.saasgym.app.ui.screen

import android.os.SystemClock
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.EsperaServidor
import com.saasgym.app.network.RetrofitClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.Response

/** Lo que se pone en el lugar de un dato mientras la API todavía no lo confirmó. */
internal const val CARGANDO = "Cargando…"

/** Antes de pedir los datos de una pantalla: si la API duerme, la espera y lleva la cuenta. */
@Stable
internal class EsperaPantalla {
    private var segundos by mutableStateOf<Int?>(null)

    /** Segundos que lleva esperando; null mientras no sea tanto como para explicarlo. */
    val lleva: Int? get() = segundos?.takeIf { it >= EsperaServidor.AVISO_DESPUES_DE_SEGUNDOS }
    val activando: Boolean get() = lleva != null

    /** Null cuando el servidor respondió; si no, por qué se dejó de esperar. */
    suspend fun esperar(salud: suspend () -> Response<*> = { RetrofitClient.apiService.salud() }): String? = withContext(Dispatchers.Main) {
        val inicio = SystemClock.elapsedRealtime()
        val reloj = launch {
            while (true) {
                delay(1000)
                segundos = ((SystemClock.elapsedRealtime() - inicio) / 1000).toInt()
            }
        }
        try {
            EsperaServidor.esperar(salud, RetrofitClient::hayInternet)
        } finally {
            reloj.cancel()
            segundos = null
        }
    }
}

/** Aviso neutro mientras el servidor despierta: no tapa lo que ya se puede usar. */
@Composable
internal fun AvisoActivando(segundos: Int) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
        shape = RoundedCornerShape(14.dp),
        color = PaletaMovil.Tarjeta,
        border = BorderStroke(1.dp, PaletaMovil.Borde)
    ) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            CircularProgressIndicator(Modifier.size(18.dp), color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
            Column {
                Text(EsperaServidor.MENSAJE_ACTIVANDO, color = PaletaMovil.Texto, fontSize = 13.sp)
                Text("Llevas esperando ${segundos / 60}:${(segundos % 60).toString().padStart(2, '0')}", color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
            }
        }
    }
}

/**
 * Deslizar hacia abajo vuelve a cargar, con el color del gimnasio. Con [activo] en false (formularios,
 * el QR) el gesto no hace nada.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Recargable(
    activo: Boolean,
    recargando: Boolean,
    onRecargar: () -> Unit,
    modifier: Modifier = Modifier,
    /** La portada sube por detrás de la barra de estado: el indicador no. */
    bajoLaBarra: Boolean = false,
    contentAlignment: Alignment = Alignment.TopCenter,
    contenido: @Composable BoxScope.() -> Unit
) {
    if (!activo) {
        Box(modifier, contentAlignment = contentAlignment, content = contenido)
        return
    }
    val estado = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = recargando,
        onRefresh = onRecargar,
        modifier = modifier.testTag("recargable"),
        state = estado,
        contentAlignment = contentAlignment,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = estado,
                isRefreshing = recargando,
                modifier = Modifier.align(Alignment.TopCenter).then(if (bajoLaBarra) Modifier.statusBarsPadding() else Modifier),
                color = MaterialTheme.colorScheme.primary,
                containerColor = PaletaMovil.Tarjeta
            )
        },
        content = contenido
    )
}
