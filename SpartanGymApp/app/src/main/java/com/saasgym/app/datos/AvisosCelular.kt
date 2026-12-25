package com.saasgym.app.datos

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.saasgym.app.MainActivity
import com.saasgym.app.R
import com.saasgym.app.network.NotificacionResponse
import com.saasgym.app.network.RetrofitClient
import com.saasgym.app.network.SessionStore
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/** Los que toca mostrar: sin leer y que no estaban la vez anterior. Null en [vistos]: es la primera vez, no se muestra ninguno. */
internal fun avisosPorMostrar(avisos: List<NotificacionResponse>, vistos: Set<String>?): List<NotificacionResponse> =
    if (vistos == null) emptyList()
    else avisos.filter { it.leida != true && it.id != null && it.id !in vistos }.take(AvisosCelular.MAXIMO)

/**
 * Pregunta cada hora si hay avisos nuevos y los pone en la barra del celular, también con la app cerrada.
 * No es al instante: para eso haría falta Firebase. Más seguido no dejaría dormir al servidor.
 */
class AvisosCelular(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val sesion = SessionStore.cargar(applicationContext) ?: return Result.success()
        try {
            val avisos = RetrofitClient.apiService.obtenerNotificaciones().takeIf { it.isSuccessful }?.body() ?: return Result.success()
            // Mientras respondía pudo entrar otra persona.
            if (SessionStore.cargar(applicationContext)?.userId != sesion.userId) return Result.success()
            val guardado = applicationContext.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE)
            val vistos = guardado.getStringSet(VISTOS, null)?.takeIf { guardado.getString(CUENTA, null) == sesion.userId }
            val nuevos = avisosPorMostrar(avisos, vistos)
            guardado.edit().putString(CUENTA, sesion.userId).putStringSet(VISTOS, avisos.mapNotNull { it.id }.toSet()).apply()
            nuevos.forEach { mostrar(applicationContext, it) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sin red o el servidor dormido: se prueba en la próxima vuelta.
        }
        return Result.success()
    }

    companion object {
        internal const val NOMBRE = "avisos-celular"
        internal const val MAXIMO = 4
        private const val CANAL = "avisos"
        private const val PREFERENCIAS = "avisos_celular"
        private const val VISTOS = "vistos"
        private const val CUENTA = "cuenta"
        private const val PERMISO = "avisos_permiso"

        fun programar(context: Context) {
            val trabajo = PeriodicWorkRequestBuilder<AvisosCelular>(1, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(NOMBRE, ExistingPeriodicWorkPolicy.KEEP, trabajo)
        }

        /** Al cerrar sesión: lo que quede en la barra es de otra persona. */
        fun cancelar(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NOMBRE)
            NotificationManagerCompat.from(context).cancelAll()
            context.getSharedPreferences(PREFERENCIAS, Context.MODE_PRIVATE).edit().clear().apply()
        }

        /** Desde Android 13 hay que pedir permiso; antes basta con instalar la app. */
        fun faltaPermiso(context: Context): Boolean = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

        /** Se pide una sola vez en la vida de la instalación: quien dijo que no, lo cambia en los ajustes del celular. */
        fun tocaPedirPermiso(context: Context): Boolean {
            if (!faltaPermiso(context)) return false
            val guardado = context.getSharedPreferences(PERMISO, Context.MODE_PRIVATE)
            if (guardado.getBoolean(PERMISO, false)) return false
            guardado.edit().putBoolean(PERMISO, true).apply()
            return true
        }

        @SuppressLint("MissingPermission") // lo mira faltaPermiso
        private fun mostrar(context: Context, aviso: NotificacionResponse) {
            if (faltaPermiso(context)) return
            val barra = NotificationManagerCompat.from(context)
            if (Build.VERSION.SDK_INT >= 26) {
                barra.createNotificationChannel(NotificationChannel(CANAL, "Avisos del gimnasio", NotificationManager.IMPORTANCE_DEFAULT))
            }
            val abrir = PendingIntent.getActivity(
                context, 0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            val mensaje = aviso.mensaje.orEmpty()
            barra.notify(
                aviso.id.hashCode(),
                NotificationCompat.Builder(context, CANAL)
                    .setSmallIcon(R.drawable.ic_aviso)
                    .setContentTitle(aviso.titulo?.ifBlank { null } ?: "Aviso de tu gimnasio")
                    .setContentText(mensaje)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(mensaje))
                    .setContentIntent(abrir)
                    .setAutoCancel(true)
                    .build()
            )
        }
    }
}
