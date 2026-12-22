package com.saasgym.app.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs

fun simboloMoneda(codigo: String?): String =
    if (codigo?.trim()?.uppercase(Locale.ROOT) == "USD") "US$" else "C$"

fun formatoMoneda(valor: Double?, codigo: String?): String {
    val simbolos = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
        decimalSeparator = '.'
    }
    val formato = DecimalFormat("#,##0.00", simbolos)
    val numero = valor ?: 0.0
    val cifras = formato.format(abs(numero))
    // "- US$ 165.00": el signo va delante del símbolo. Lo que redondea a cero no lo lleva.
    val signo = if (numero < 0 && cifras.any { it in '1'..'9' }) "- " else ""
    return "$signo${simboloMoneda(codigo)} $cifras"
}
