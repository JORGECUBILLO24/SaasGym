package com.saasgym.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.io.IOException

/** Lado mayor de la foto que se manda a la IA: suficiente para ver el cuerpo o el plato. */
const val LADO_FOTO_ANALISIS = 1024

/**
 * Potencia de 2 para decodificar sin cargar la foto entera en memoria (una foto de 12 MP
 * ocupa ~48 MB como bitmap). Función pura, para poder testearla sin dispositivo.
 */
fun calcularMuestreo(anchoOriginal: Int, altoOriginal: Int, ladoMaximo: Int = LADO_FOTO_ANALISIS): Int {
    if (anchoOriginal <= 0 || altoOriginal <= 0) return 1
    var muestreo = 1
    while (maxOf(anchoOriginal, altoOriginal) / (muestreo * 2) >= ladoMaximo) {
        muestreo *= 2
    }
    return muestreo
}

/** Grados a rotar según la orientación EXIF que guarda la cámara. */
fun gradosPorOrientacion(orientacion: Int): Float = when (orientacion) {
    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
    else -> 0f
}

/**
 * Lee la foto, la endereza, la reduce a [LADO_FOTO_ANALISIS] px y la devuelve como data URL
 * JPEG. Llamar fuera del hilo principal.
 */
fun prepararFotoParaAnalisis(context: Context, uri: Uri): String {
    val resolver = context.contentResolver
    val limites = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, limites) }
    if (limites.outWidth <= 0 || limites.outHeight <= 0) throw IOException("No se pudo leer la imagen.")

    val opciones = BitmapFactory.Options().apply { inSampleSize = calcularMuestreo(limites.outWidth, limites.outHeight) }
    val original = resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it, null, opciones) }
        ?: throw IOException("No se pudo leer la imagen.")
    val orientacion = runCatching {
        resolver.openInputStream(uri).use { flujo ->
            if (flujo == null) ExifInterface.ORIENTATION_NORMAL
            else ExifInterface(flujo).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

    val (ancho, alto) = calcularDimensionesEscaladas(original.width, original.height, LADO_FOTO_ANALISIS)
    var bitmap = if (ancho != original.width) Bitmap.createScaledBitmap(original, ancho, alto, true) else original
    val grados = gradosPorOrientacion(orientacion)
    if (grados != 0f) {
        bitmap = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(grados) }, true)
    }
    val salida = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, salida)
    return "data:image/jpeg;base64," + Base64.encodeToString(salida.toByteArray(), Base64.NO_WRAP)
}
