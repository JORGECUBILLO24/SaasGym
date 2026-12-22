package com.saasgym.app.datos

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** [fallo]: ya se intentó y espera para volver a probar. Sin nada de eso, espera red o unos segundos. */
data class TrabajoSubida(val corriendo: Boolean = false, val fallo: Boolean = false)

internal fun resumir(trabajos: List<Pair<WorkInfo.State, Int>>): TrabajoSubida {
    val corriendo = trabajos.any { (estado, _) -> estado == WorkInfo.State.RUNNING }
    return TrabajoSubida(corriendo, !corriendo && trabajos.any { (estado, intentos) -> estado == WorkInfo.State.ENQUEUED && intentos > 0 })
}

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
         * Una sola subida a la vez. Con [enseguida] (tocar un check, entrar, volver a la app) se deja
         * de esperar el próximo reintento, que puede estar a horas. Sin él se respeta esa espera.
         */
        suspend fun programar(context: Context, enseguida: Boolean = true) {
            val trabajo = OneTimeWorkRequestBuilder<SubidaPendientes>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setInitialDelay(3, TimeUnit.SECONDS) // junta varios checks seguidos
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            withContext(Dispatchers.IO) {
                val manager = WorkManager.getInstance(context)
                val corriendo = manager.getWorkInfosForUniqueWork(NOMBRE).get().any { it.state == WorkInfo.State.RUNNING }
                manager.enqueueUniqueWork(NOMBRE, politica(corriendo, enseguida), trabajo)
            }
        }

        /**
         * La que ya está corriendo no se corta: un «marcar» a medio enviar y el «desmarcar» que le
         * sigue podrían llegar a la API en desorden.
         */
        internal fun politica(corriendo: Boolean, enseguida: Boolean) = when {
            !enseguida -> ExistingWorkPolicy.KEEP
            corriendo -> ExistingWorkPolicy.APPEND_OR_REPLACE
            else -> ExistingWorkPolicy.REPLACE
        }

        /** Para mostrar cómo va la subida. */
        fun observar(context: Context): Flow<TrabajoSubida> =
            WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(NOMBRE)
                .map { trabajos -> resumir(trabajos.map { it.state to it.runAttemptCount }) }.distinctUntilChanged()

        fun cancelar(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NOMBRE)
        }
    }
}
