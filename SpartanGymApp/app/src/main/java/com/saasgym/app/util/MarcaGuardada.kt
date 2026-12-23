package com.saasgym.app.util

import android.content.Context
import com.google.gson.Gson
import com.saasgym.app.network.AppConfigResponse

/** La marca del último gimnasio, guardada con su código: con otro código, o sin él, todo es SaasGym. */
internal object MarcaGuardada {
    private fun preferencias(contexto: Context) = contexto.getSharedPreferences("gym_branding", Context.MODE_PRIVATE)

    fun guardar(contexto: Context, codigo: String, marca: AppConfigResponse) {
        // Se borra lo anterior, también lo que dejó la versión que guardaba campo por campo.
        preferencias(contexto).edit().clear().putString("codigo", codigo).putString("marca", Gson().toJson(marca)).apply()
    }

    fun leer(contexto: Context, codigo: String): AppConfigResponse {
        val guardado = preferencias(contexto)
        if (codigo.isBlank() || guardado.getString("codigo", null) != codigo) return AppConfigResponse()
        return runCatching { Gson().fromJson(guardado.getString("marca", null), AppConfigResponse::class.java) }.getOrNull()
            ?: AppConfigResponse()
    }
}
