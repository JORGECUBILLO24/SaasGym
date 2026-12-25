package com.saasgym.app.ui.screen

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.CuentaBancariaApp
import com.saasgym.app.network.ReservaClaseRequest
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SaasGymApi
import com.saasgym.app.network.SesionClaseResponse
import com.saasgym.app.network.mensajeDeError
import com.saasgym.app.ui.components.escalaAlPresionar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import retrofit2.Response

internal fun lugaresDe(clase: SesionClaseResponse): String {
    val quedan = (clase.cupo ?: 0) - (clase.ocupados ?: 0)
    return when {
        clase.empezo == true -> "Ya empezó"
        quedan <= 0 -> "Llena"
        quedan == 1 -> "Queda 1 lugar"
        else -> "Quedan $quedan lugares"
    }
}

/** La página de pago del gimnasio; null si no hay o no es una dirección segura. */
internal fun enlaceDePago(cuenta: CuentaBancariaApp): String? =
    cuenta.enlacePago?.trim()?.takeIf { it.startsWith("https://", ignoreCase = true) }

/** Las clases de los próximos siete días, con el lugar del socio. */
@Composable
internal fun ClasesSocio(onVolver: () -> Unit, api: SaasGymApi = RetrofitClient.apiService) {
    val scope = rememberCoroutineScope()
    var clases by remember { mutableStateOf<List<SesionClaseResponse>?>(null) }
    var errorCarga by remember { mutableStateOf<String?>(null) }
    var errorEnvio by remember { mutableStateOf<String?>(null) }
    var enviando by remember { mutableStateOf<String?>(null) }
    var intento by remember { mutableIntStateOf(0) }

    suspend fun cargar() {
        try {
            val r = api.clases()
            val cuerpo = r.body()
            if (r.isSuccessful && cuerpo != null) { clases = cuerpo; errorCarga = null } else errorCarga = motivoFallo(r.code())
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            errorCarga = motivoFallo(null)
        }
    }
    LaunchedEffect(intento) { errorCarga = null; cargar() }

    fun enviar(clase: SesionClaseResponse, pedido: suspend () -> Response<*>) {
        if (enviando != null) return
        enviando = claveDe(clase)
        errorEnvio = null
        scope.launch {
            try {
                val r = pedido()
                if (!r.isSuccessful) errorEnvio = mensajeDeError(r.errorBody()?.string()) ?: motivoFallo(r.code())
                cargar()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                errorEnvio = motivoFallo(null)
            } finally {
                enviando = null
            }
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        BotonVolver(onVolver)
        Column { SeccionHeader("Clases", "Aparta tu lugar para los próximos siete días") }
        errorEnvio?.let { Mensaje(it, esError = true) }
        val lista = clases
        when {
            lista == null && errorCarga == null -> Box(Modifier.fillMaxWidth().padding(vertical = 40.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary, strokeWidth = 2.dp)
            }
            lista == null -> {
                EstadoVacio("No se pudieron cargar las clases", errorCarga.orEmpty())
                TextButton(onClick = { intento++ }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Reintentar", fontWeight = FontWeight.Bold) }
            }
            lista.isEmpty() -> EstadoVacio("Sin clases esta semana", "Cuando el gimnasio publique clases, las verás aquí.")
            else -> lista.groupBy { it.fecha.orEmpty() }.forEach { (fecha, delDia) ->
                Text(if (fecha.isBlank()) "Sin fecha" else tituloFecha(fecha), color = PaletaMovil.Texto, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                delDia.forEach { clase ->
                    TarjetaClase(
                        clase = clase,
                        enviando = enviando == claveDe(clase),
                        libre = enviando == null,
                        onApartar = { enviar(clase) { api.reservarClase(clase.claseId.orEmpty(), ReservaClaseRequest(fecha)) } },
                        onSoltar = { enviar(clase) { api.soltarClase(clase.miReserva.orEmpty()) } }
                    )
                }
            }
        }
    }
}

private fun claveDe(clase: SesionClaseResponse) = "${clase.claseId} ${clase.fecha}"

@Composable
private fun TarjetaClase(clase: SesionClaseResponse, enviando: Boolean, libre: Boolean, onApartar: () -> Unit, onSoltar: () -> Unit) {
    val mia = clase.miReserva != null
    val abierta = clase.empezo != true
    Surface(
        modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = PaletaMovil.Tarjeta,
        border = BorderStroke(1.dp, if (mia) PaletaMovil.Verde.copy(alpha = 0.6f) else PaletaMovil.Borde)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(hora12(clase.hora), color = PaletaMovil.TextoSuave, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(clase.nombre.orEmpty(), color = PaletaMovil.Texto, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Text(listOfNotNull(clase.instructor, clase.sucursal, clase.minutos?.let { "$it min" }).filter { it.isNotBlank() }.joinToString(", "),
                color = PaletaMovil.TextoSecundario, fontSize = 13.sp)
            clase.descripcion?.takeIf { it.isNotBlank() }?.let { Text(it, color = PaletaMovil.TextoSuave, fontSize = 13.sp, lineHeight = 18.sp) }
            Text(if (mia) "Tienes tu lugar" else lugaresDe(clase), color = if (mia) PaletaMovil.Verde else PaletaMovil.TextoSuave, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            val boton = Modifier.fillMaxWidth().padding(top = 4.dp).heightIn(min = 48.dp)
            when {
                !abierta -> Unit
                mia -> OutlinedButton(onClick = onSoltar, enabled = libre, modifier = boton, shape = RoundedCornerShape(12.dp)) {
                    Text(if (enviando) "Soltando…" else "Soltar mi lugar", color = PaletaMovil.Texto, fontWeight = FontWeight.Bold)
                }
                (clase.ocupados ?: 0) < (clase.cupo ?: 0) -> Button(onClick = onApartar, enabled = libre, modifier = boton, shape = RoundedCornerShape(12.dp)) {
                    Text(if (enviando) "Apartando…" else "Apartar mi lugar", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** La entrada a Clases desde Inicio. */
@Composable
internal fun TarjetaClases(onClick: () -> Unit) {
    val interaccion = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 58.dp).escalaAlPresionar(interaccion).clip(RoundedCornerShape(16.dp))
            .background(PaletaMovil.Tarjeta)
            .clickable(interactionSource = interaccion, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.Event, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(21.dp))
        Column(Modifier.weight(1f).padding(start = 10.dp)) {
            Text("Clases", color = PaletaMovil.Texto, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text("Mira la semana y aparta tu lugar", color = PaletaMovil.TextoSecundario, fontSize = 12.sp)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = PaletaMovil.TextoSecundario, modifier = Modifier.size(16.dp))
    }
}
