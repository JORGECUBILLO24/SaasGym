package com.saasgym.app.ui.screen

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.saasgym.app.network.ObjetivoFisicoResponse
import com.saasgym.app.network.SessionStore
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

// Las calorías y los macros salen de fórmulas promedio: en pantalla son siempre una estimación
// (redondeada y con su aviso). Lo que guarda la API no se toca.

internal const val AVISO_ESTIMACION =
    "Es un cálculo aproximado. Consulta con un nutricionista o médico antes de cambiar tu alimentación."

internal const val AVISO_PROFESIONAL =
    "Te recomendamos hacer este cambio acompañado por un profesional de la salud: es más seguro y más fácil de sostener."

/** Los mismos textos que manda la API. */
internal const val AVISO_BAJO_PESO = "Tu peso está por debajo de lo saludable, así que no calculamos " +
    "una meta para bajar de peso: estas calorías son para mantenerlo."
internal const val AVISO_MENOR = "Eres menor de 18 años, así que no calculamos un déficit: estas calorías son para mantenerte."
internal const val VE_A_UN_PROFESIONAL = "Con un IMC menor de 16 no calculamos calorías ni macros: " +
    "habla con un médico o nutricionista antes de cambiar tu alimentación o tu entrenamiento."

/** Al múltiplo de [paso] más cercano. */
internal fun redondearA(valor: Int, paso: Int): Int = (valor / paso.toDouble()).roundToInt() * paso

/** «aprox. 2,350 kcal», de 50 en 50. */
internal fun kcalAprox(kcal: Int): String = String.format(Locale.US, "aprox. %,d kcal", redondearA(kcal, 50))

/** «aprox. 155 g», de 5 en 5. */
internal fun gramosAprox(gramos: Int?): String = if (gramos == null) "—" else "aprox. ${redondearA(gramos, 5)} g"

internal fun String.conMayuscula(): String = replaceFirstChar { it.uppercase() }

internal data class MetaVisible(val kcal: Int, val proteinaG: Int?, val carbohidratosG: Int?, val grasasG: Int?)

/** Con bajo peso o menos de 18 años no se habla de déficit. */
internal fun sinDeficit(o: ObjetivoFisicoResponse): Boolean =
    o.objetivo != "GANAR_MUSCULO" && ((o.edad ?: 99) < 18 || (o.imc ?: 99.0) < 18.5)

/**
 * Lo que se puede mostrar de un objetivo; null si no corresponde ningún número (IMC menor de 16).
 * La API ya aplica la regla del bajo peso; aquí se repite para una API que aún no la tenga.
 */
internal fun metaVisible(o: ObjetivoFisicoResponse): MetaVisible? {
    val kcal = o.caloriasObjetivoKcal ?: return null
    val imc = o.imc ?: 99.0
    if (imc < 16) return null
    val gasto = o.gastoDiarioKcal
    if (imc < 18.5 && gasto != null && kcal < gasto) {
        val grasas = (gasto * 0.25 / 9).roundToInt()
        val carbos = o.proteinaG?.let { max(0, ((gasto - it * 4 - grasas * 9) / 4.0).roundToInt()) }
        return MetaVisible(gasto, o.proteinaG, carbos, grasas)
    }
    return MetaVisible(kcal, o.proteinaG, o.carbohidratosG, o.grasasG)
}

/** El aviso, con letra legible. Con IMC mayor de 40 se destaca y recomienda acompañamiento. */
@Composable
internal fun AvisoEstimacion(imc: Double? = null) {
    val destacado = (imc ?: 0.0) > 40
    Surface(
        Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp),
        color = if (destacado) PaletaMovil.Ambar.copy(alpha = 0.14f) else PaletaMovil.Tarjeta,
        border = BorderStroke(if (destacado) 2.dp else 1.dp, if (destacado) PaletaMovil.Ambar else PaletaMovil.Borde)
    ) {
        Row(Modifier.padding(14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Rounded.Info, null, tint = if (destacado) PaletaMovil.Ambar else PaletaMovil.TextoSuave, modifier = Modifier.size(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(AVISO_ESTIMACION, color = PaletaMovil.Texto, fontSize = 14.sp, lineHeight = 20.sp)
                if (destacado) Text(AVISO_PROFESIONAL, color = PaletaMovil.Texto, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private fun avisos(context: Context) = context.getSharedPreferences("avisos_vistos", Context.MODE_PRIVATE)
private fun claveAviso(context: Context) = "estimacion_" + (SessionStore.ultimaCuenta(context)?.usuarioId ?: "")

internal fun marcarAvisoEstimacionVisto(context: Context) {
    avisos(context).edit().putBoolean(claveAviso(context), true).apply()
}

internal fun avisoEstimacionVisto(context: Context): Boolean = avisos(context).getBoolean(claveAviso(context), false)

/** La primera vez que alguien ve su meta, el aviso pide un «Entendido»; después basta el texto fijo. */
@Composable
internal fun PrimerAvisoEstimacion() {
    val context = LocalContext.current
    var mostrar by remember { mutableStateOf(!avisoEstimacionVisto(context)) }
    if (!mostrar) return
    AlertDialog(
        onDismissRequest = { mostrar = false },
        containerColor = PaletaMovil.Tarjeta,
        title = { Text("Antes de seguir", color = PaletaMovil.Texto) },
        text = { Text(AVISO_ESTIMACION, color = PaletaMovil.Texto, fontSize = 15.sp, lineHeight = 22.sp) },
        confirmButton = {
            TextButton(onClick = { marcarAvisoEstimacionVisto(context); mostrar = false }) { Text("Entendido", fontWeight = FontWeight.Bold) }
        }
    )
}
