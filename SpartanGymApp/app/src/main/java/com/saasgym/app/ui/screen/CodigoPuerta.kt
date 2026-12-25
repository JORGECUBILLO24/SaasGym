package com.saasgym.app.ui.screen

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.fragment.app.FragmentActivity
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.saasgym.app.network.AsistenciaQrTokenResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.mensajeDeError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import retrofit2.Response

/** Se pide otro antes de que venza, para que nadie llegue a la puerta con uno viejo. */
private const val MARGEN_SEGUNDOS = 30L

/** El código del socio para el lector de un torniquete o una puerta. Sirve una sola vez y se renueva solo. */
@Composable
internal fun CodigoPuerta(pedir: suspend () -> Response<AsistenciaQrTokenResponse> = { RetrofitClient.apiService.obtenerQrAsistencia() }) {
    var codigo by remember { mutableStateOf<Bitmap?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var vuelta by remember { mutableIntStateOf(0) }

    LaunchedEffect(vuelta) {
        while (true) {
            codigo = null
            error = null
            val espera = try {
                val respuesta = pedir()
                val token = respuesta.body()?.token
                if (respuesta.isSuccessful && token != null) {
                    codigo = dibujarQr(token)
                    ((respuesta.body()?.ttlSegundos ?: 60L) - MARGEN_SEGUNDOS).coerceAtLeast(15L)
                } else {
                    error = mensajeDeError(respuesta.errorBody()?.string()) ?: "No se pudo generar tu código."
                    null
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                error = motivoFallo(null)
                null
            } ?: return@LaunchedEffect
            delay(espera * 1000)
        }
    }
    BrilloAlMaximo()

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = PaletaMovil.Campo,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.34f))
    ) {
        Column(Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Tu código de entrada", color = PaletaMovil.Texto, fontSize = 20.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(
                "Acércalo al lector de la puerta. Sirve una sola vez y se renueva solo.",
                color = PaletaMovil.TextoSecundario, fontSize = 13.sp, textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(20.dp))
            // Siempre blanco, también con el tema oscuro: los lectores necesitan el contraste.
            Box(
                Modifier.widthIn(max = 280.dp).fillMaxWidth().aspectRatio(1f).background(Color.White, RoundedCornerShape(12.dp)).padding(8.dp),
                contentAlignment = Alignment.Center
            ) {
                val listo = codigo
                when {
                    listo != null -> Image(
                        listo.asImageBitmap(), "Código QR de entrada", Modifier.fillMaxWidth().aspectRatio(1f), filterQuality = FilterQuality.None
                    )
                    error != null -> Text(error.orEmpty(), color = Color(0xFF1B1B1F), fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(12.dp))
                    else -> CircularProgressIndicator(color = Color(0xFF1B1B1F))
                }
            }
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { vuelta++ }) {
                Text(if (error != null) "Reintentar" else "Generar otro", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Con poco brillo muchos lectores no leen la pantalla. Al salir vuelve como estaba. */
@Composable
private fun BrilloAlMaximo() {
    val ventana = (LocalContext.current as? FragmentActivity)?.window ?: return
    DisposableEffect(ventana) {
        val antes = ventana.attributes.screenBrightness
        ventana.attributes = ventana.attributes.apply { screenBrightness = 1f }
        onDispose { ventana.attributes = ventana.attributes.apply { screenBrightness = antes } }
    }
}

/** Un punto por módulo; la pantalla lo agranda sin difuminarlo. */
internal fun dibujarQr(texto: String): Bitmap {
    val matriz = QRCodeWriter().encode(texto, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.MARGIN to 4))
    val puntos = IntArray(matriz.width * matriz.height) { if (matriz[it % matriz.width, it / matriz.width]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(puntos, matriz.width, matriz.height, Bitmap.Config.ARGB_8888)
}
