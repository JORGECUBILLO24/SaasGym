package com.saasgym.app.datos

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Sube lo pendiente apenas haya red, también con la app cerrada. */
class SubidaPendientes(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = try {
        when (DatosLocales.de(applicationContext).subidor.subir()) {
            ResultadoSubida.LISTO -> Result.success()
            ResultadoSubida.REINTENTAR -> Result.retry()
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        Result.retry() // p. ej. el celular sin espacio: lo pendiente sigue guardado
    }

    companion object {
        internal const val NOMBRE = "subir-pendientes"

        /**
         * Una sola subida a la vez. Reemplaza a la anterior a propósito: si esa esperaba horas por
         * sus reintentos, tocar un check o abrir la app vuelve a probar enseguida. Cortar una subida
         * a la mitad no pierde nada: lo que no confirmó la API sigue pendiente.
         */
        fun programar(context: Context) {
            val trabajo = OneTimeWorkRequestBuilder<SubidaPendientes>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(3, TimeUnit.SECONDS) // junta varios checks seguidos
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOMBRE, ExistingWorkPolicy.REPLACE, trabajo)
        }

        fun cancelar(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NOMBRE)
        }
    }
}
