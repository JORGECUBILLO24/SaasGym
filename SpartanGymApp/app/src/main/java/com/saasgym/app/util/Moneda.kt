package com.saasgym.app.util

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

fun simboloMoneda(codigo: String?): String =
    if (codigo?.trim()?.uppercase(Locale.ROOT) == "USD") "US$" else "C$"

fun formatoMoneda(valor: Double?, codigo: String?): String {
    val simbolos = DecimalFormatSymbols(Locale.US).apply {
        groupingSeparator = ','
        decimalSeparator = '.'
    }
    val formato = DecimalFormat("#,##0.00", simbolos)
    return "${simboloMoneda(codigo)} ${formato.format(valor ?: 0.0)}"
}
