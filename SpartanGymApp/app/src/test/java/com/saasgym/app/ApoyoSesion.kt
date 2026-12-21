package com.saasgym.app

import android.util.Base64
import com.saasgym.app.network.SesionGuardada

/** Token de mentira con la forma de los de la API: solo importan el gimnasio y el vencimiento. */
internal fun tokenDePrueba(gimnasio: String? = "gym-1", vencido: Boolean = false, marca: String = "x"): String {
    val exp = System.currentTimeMillis() / 1000L + if (vencido) -60 else 3600
    val datos = """{"marca":"$marca","exp":$exp${gimnasio?.let { ""","gimnasioId":"$it"""" }.orEmpty()}}"""
    return "e30." + Base64.encodeToString(datos.toByteArray(), Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING) + ".firma"
}

internal fun sesionDe(usuario: String, rol: String = "ROLE_SOCIO", vencida: Boolean = false, marca: String = usuario) =
    SesionGuardada(tokenDePrueba(vencido = vencida, marca = marca), "$usuario@ejemplo.test", rol, usuario)
